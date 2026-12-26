package com.voltline.vime.ime

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.graphics.Color
import android.util.AtomicFile
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.UUID

internal fun InputStream.readBounded(limit: Int): ByteArray {
    val bytes = ByteArrayOutputStream()
    val chunk = ByteArray(8192)
    while (true) {
        val n = read(chunk)
        if (n < 0) break
        require(bytes.size() + n <= limit)
        bytes.write(chunk, 0, n)
    }
    return bytes.toByteArray()
}

internal data class SkinArt(
    val background: ImageBitmap?,
    val images: Map<String, ImageBitmap>,
    val keyOpacity: Float,
    val shadow: Float,
    val radius: Float,
    val caption: String,
    val spaceCaption: Boolean,
    val returnIcon: Boolean,
    val diamonds: Int?,
    val font: String,
) {
    fun image(role: String) = images[role] ?: if (role.startsWith("letter.")) images["letter"] else null
}

/** Keep the original encoded artwork during style edits, including roles unknown to this build. */
internal data class SkinDraft(
    val skin: CustomSkin,
    val art: SkinArt,
    val author: String,
    val pattern: Int,
    val document: JSONObject,
)

/** vime.skin.v1 carries image bytes, never paths. The list of installed skins
 *  stays small. Only open the current skin's assets and downsample on an IO thread. */
internal object PortableSkin {
    const val LIMIT = 8 * 1024 * 1024
    private val color = Regex("#[0-9A-Fa-f]{6}")
    private val uuid = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")

    private fun file(context: Context, id: String): AtomicFile {
        require(uuid.matches(id))
        return AtomicFile(File(context.filesDir, "skins/$id.vimeskin"))
    }

    private fun decode(doc: JSONObject): Pair<CustomSkin, SkinArt> {
        require(doc.getString("format") == "vime.skin.v1" && uuid.matches(doc.getString("id")))
        val name = (doc.get("name") as String).trim()
        require(name.isNotBlank() && name.codePointCount(0, name.length) <= 60 && doc.optString("author").length <= 100)
        val palette = doc.getJSONObject("palette")
        fun ink(key: String) = Color.parseColor(palette.getString(key).also { require(color.matches(it)) })
        val text = ink("text")
        val dark = 299 * Color.red(text) + 587 * Color.green(text) + 114 * Color.blue(text) > 127500
        val skin = CustomSkin(doc.getString("id"), name, dark, ink("background"), ink("key"), ink("utility"),
            ink("pressed"), text, ink("accent"))
        val pattern = ink("pattern")
        val style = doc.getJSONObject("style")
        fun number(key: String, default: Float, max: Float): Float =
            if (!style.has(key)) default else (style.get(key) as Number).toFloat().also { require(it in 0f..max) }
        val caption = style.optString("captionPosition", "below")
        val font = style.optString("font", "system")
        val design = style.optString("pattern", "none")
        require(caption in setOf("below", "corner", "hidden") && design in setOf("none", "diamonds") &&
            font in setOf("system", "rounded", "handwritten"))
        val assets = doc.getJSONObject("images")
        val keys = doc.getJSONObject("keyImages")
        require(assets.length() <= 40 && keys.length() <= 64)
        val background = if (doc.isNull("backgroundImage")) null else doc.getString("backgroundImage")
        val mapping = keys.keys().asSequence().associateWith { keys.get(it) as String }
        val referenced = mapping.values.toSet() + listOfNotNull(background)
        require(referenced.all(assets::has))
        val decoded = mutableMapOf<String, ImageBitmap>()
        var pixels = 0
        for (id in assets.keys()) {
            require(id.length in 1..64)
            val data = Base64.decode(assets.getString(id), Base64.DEFAULT)
            require(data.size in 1..(2 * 1024 * 1024))
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, options)
            require(options.outMimeType in setOf("image/png", "image/jpeg"))
            require(options.outWidth in 1..2048 && options.outHeight in 1..2048)
            pixels += options.outWidth * options.outHeight
            require(pixels <= 5_000_000)
            val max = when (id) {
                background -> 1024
                mapping["space"] -> 512
                else -> if (referenced.size > 16) 128 else 256
            }
            options.inJustDecodeBounds = false
            while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize.coerceAtLeast(1) > max)
                options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
            val bitmap = requireNotNull(BitmapFactory.decodeByteArray(data, 0, data.size, options))
            if (id in referenced) decoded[id] = bitmap.asImageBitmap() else bitmap.recycle()
        }
        return skin to SkinArt(background?.let(decoded::getValue), mapping.mapValues { decoded.getValue(it.value) },
            number("keyOpacity", 1f, 1f), number("shadowOpacity", 0.18f, 0.5f), number("cornerRadius", 7f, 24f),
            caption, style.optBoolean("spaceCaption", true), style.optBoolean("returnIcon", false),
            if (design == "diamonds") pattern else null, font)
    }

    /** What an imported file holds, checked in full before anything is saved
     *  (KeyboardSkinImportView shows it first). */
    class Incoming(val skin: CustomSkin, val art: SkinArt?, val author: String, val images: Int, internal val data: ByteArray)

    fun peek(data: ByteArray): Incoming {
        require(data.size <= LIMIT)
        val doc = JSONObject(data.decodeToString())
        if (doc.optString("format") == "vime_skin_v1") return Incoming(requireNotNull(CustomSkin.fromJson(doc)), null, "", 0, data)
        val (skin, art) = decode(doc)
        return Incoming(skin, art, doc.optString("author").trim(), doc.getJSONObject("images").length(), data)
    }

    /** Installs a file as a new skin beside the others, without a preview. */
    fun install(context: Context, data: ByteArray): CustomSkin = install(context, peek(data), keepBoth = true, taken = emptySet())

    /** Saves a previewed skin under its own ID, replacing a skin with that ID,
     *  unless `keepBoth`: then the copy gets a new ID. A name already used by
     *  another skin gets a number, as AppRouter.addImported does. */
    fun install(context: Context, incoming: Incoming, keepBoth: Boolean, taken: Set<String>): CustomSkin {
        val doc = JSONObject(incoming.data.decodeToString())
        val legacy = doc.optString("format") == "vime_skin_v1"
        val id = if (keepBoth || !uuid.matches(incoming.skin.id)) UUID.randomUUID().toString() else incoming.skin.id
        val skin = incoming.skin.copy(id = id, name = copyName(incoming.skin.name, taken))
        if (!legacy) write(context, id, doc.put("id", id).put("name", skin.name).toString().toByteArray())
        return skin
    }

    /** "系统" becomes "系统 2", and "系统 2" becomes "系统 3", skipping names in use. */
    fun copyName(name: String, taken: Set<String>): String {
        if (name !in taken) return name
        var base = name
        var number = 2
        val space = name.lastIndexOf(' ')
        val value = if (space >= 0) name.substring(space + 1).toIntOrNull() else null
        if (value != null && value in 1 until 1_000_000) { base = name.substring(0, space); number = value + 1 }
        while (true) {
            val suffix = " $number"
            // Skin names are limited to 60 characters.
            val count = minOf(base.codePointCount(0, base.length), 60 - suffix.length)
            val candidate = base.substring(0, base.offsetByCodePoints(0, count)) + suffix
            if (candidate !in taken) return candidate
            number++
        }
    }

    private fun write(context: Context, id: String, bytes: ByteArray) {
        val out = file(context, id)
        require(bytes.size <= LIMIT)
        val stream = out.startWrite()
        try {
            stream.write(bytes)
            out.finishWrite(stream)
        } catch (error: Exception) {
            out.failWrite(stream)
            throw error
        }
    }

    private fun read(context: Context, id: String): JSONObject? {
        if (!uuid.matches(id)) return null
        val source = file(context, id)
        if (!source.baseFile.exists()) return null
        return JSONObject(source.openRead().use { it.readBounded(LIMIT).decodeToString() })
    }

    fun art(context: Context, id: String) = read(context, id)?.let { decode(it).second }

    fun remove(context: Context, id: String) {
        if (uuid.matches(id)) file(context, id).delete()
    }

    private fun document(context: Context, skin: CustomSkin): JSONObject {
        val doc = read(context, skin.id) ?: JSONObject().put("format", "vime.skin.v1").put("author", "")
            .put("id", if (uuid.matches(skin.id)) skin.id else UUID.randomUUID().toString())
            .put("style", JSONObject()).put("images", JSONObject()).put("keyImages", JSONObject())
        val palette = doc.optJSONObject("palette") ?: JSONObject().put("pattern", "#E3D6C8")
        fun hex(argb: Int) = "#%06X".format(argb and 0xffffff)
        palette.put("background", hex(skin.board)).put("key", hex(skin.key)).put("utility", hex(skin.utility))
            .put("pressed", hex(skin.pressed)).put("text", hex(skin.text)).put("accent", hex(skin.accent))
        doc.put("palette", palette).put("name", skin.name)
        return doc
    }

    fun export(context: Context, skin: CustomSkin): ByteArray {
        val doc = document(context, skin)
        decode(doc)
        return doc.toString().toByteArray().also { require(it.size <= LIMIT) }
    }

    fun draft(context: Context, skin: CustomSkin, radius: Float? = null): SkinDraft {
        val doc = document(context, skin)
        radius?.let { doc.getJSONObject("style").put("cornerRadius", it.toDouble()) }
        val (_, art) = decode(doc)
        return SkinDraft(skin, art, doc.optString("author"), Color.parseColor(doc.getJSONObject("palette").getString("pattern")), doc)
    }

    fun encode(draft: SkinDraft): ByteArray {
        val doc = JSONObject(draft.document.toString())
        val skin = draft.skin
        doc.put("name", skin.name.trim()).put("author", draft.author)
        fun hex(argb: Int) = "#%06X".format(argb and 0xffffff)
        doc.getJSONObject("palette").put("background", hex(skin.board)).put("pattern", hex(draft.pattern))
            .put("key", hex(skin.key)).put("utility", hex(skin.utility)).put("pressed", hex(skin.pressed))
            .put("text", hex(skin.text)).put("accent", hex(skin.accent))
        with(draft.art) {
            doc.getJSONObject("style").put("font", font).put("pattern", if (diamonds == null) "none" else "diamonds")
                .put("cornerRadius", radius.toDouble()).put("shadowOpacity", shadow.toDouble())
                .put("keyOpacity", keyOpacity.toDouble()).put("captionPosition", caption)
                .put("spaceCaption", spaceCaption).put("returnIcon", returnIcon)
        }
        val bytes = doc.toString().toByteArray()
        require(bytes.size <= LIMIT)
        decode(doc)
        return bytes
    }

    fun save(context: Context, draft: SkinDraft): CustomSkin {
        val data = encode(draft)
        val skin = draft.skin
        val id = draft.document.getString("id")
        write(context, id, data)
        // Upgrade old Android-only IDs to the UUID carried by the portable file.
        val saved = skin.copy(id = id, name = skin.name.trim())
        CustomSkinStore.upsert(context, saved, previousId = skin.id)
        return saved
    }

    // Only the selected image leaves the picker. Keep compressed originals for every other role.
    fun replaceImage(context: Context, draft: SkinDraft, role: String, uri: Uri?): SkinDraft {
        val doc = JSONObject(draft.document.toString())
        val images = doc.getJSONObject("images")
        val bindings = doc.getJSONObject("keyImages")
        val id = uri?.let {
            val source = ImageDecoder.createSource(context.contentResolver, it)
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                require(!info.isAnimated)
                val cap = if (role == "background") 1024 else 512
                val scale = maxOf(info.size.width, info.size.height).toFloat() / cap
                if (scale > 1) decoder.setTargetSize((info.size.width / scale).toInt().coerceAtLeast(1),
                    (info.size.height / scale).toInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            val out = ByteArrayOutputStream()
            try {
                check(bitmap.compress(if (bitmap.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 85, out))
            } finally { bitmap.recycle() }
            val key = "photo-" + UUID.randomUUID()
            images.put(key, Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP))
            key
        }
        if (role == "background") doc.put("backgroundImage", id) else bindings.put(role, id)
        val used = bindings.keys().asSequence().map { bindings.getString(it) }.toSet() + doc.optString("backgroundImage")
        images.keys().asSequence().toList().filterNot { it in used }.forEach { images.remove(it) }
        require(doc.toString().toByteArray().size <= LIMIT)
        val updated = decode(doc).second
        return draft.copy(document = doc, art = draft.art.copy(background = updated.background, images = updated.images))
    }
}
