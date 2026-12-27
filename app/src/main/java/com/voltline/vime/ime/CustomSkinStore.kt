package com.voltline.vime.ime

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.util.AtomicFile
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import com.voltline.vime.keyboard.Palette
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** A user-created or imported `.vimeskin` colour skin (aligned with iOS KeyboardSkin). */
data class CustomSkin(
    val id: String,
    val name: String,
    val dark: Boolean,
    val board: Int,
    val key: Int,
    val utility: Int,
    val pressed: Int,
    val text: Int,
    val accent: Int,
) {
    fun toPalette(): Palette = Palette(
        board = Color(board),
        key = Color(key),
        utility = Color(utility),
        pressed = Color(pressed),
        text = Color(text),
        accent = Color(accent),
        divider = if (dark) Color(0xFF2D2D2D) else Color.Black.copy(alpha = 0.12f),
        dark = dark,
    )

    fun toJson(): JSONObject = JSONObject()
        .put("format", "vime_skin_v1")
        .put("id", id)
        .put("name", name)
        .put("dark", dark)
        .put("board", hexColor(board))
        .put("key", hexColor(key))
        .put("utility", hexColor(utility))
        .put("pressed", hexColor(pressed))
        .put("text", hexColor(text))
        .put("accent", hexColor(accent))

    companion object {
        fun hexColor(argb: Int): String = String.format("#%08X", argb)

        fun parseColor(hex: String, fallback: Int): Int = runCatching {
            android.graphics.Color.parseColor(hex.trim())
        }.getOrDefault(fallback)

        fun fromJson(obj: JSONObject): CustomSkin? {
            val name = obj.optString("name").trim().ifEmpty { return null }
            val id = obj.optString("id").trim().ifEmpty { "skin_${System.currentTimeMillis()}" }
            val dark = obj.optBoolean("dark", false)
            return CustomSkin(
                id = id,
                name = name,
                dark = dark,
                board = parseColor(obj.optString("board"), if (dark) 0xFF1A1D26.toInt() else 0xFFE8E9EC.toInt()),
                key = parseColor(obj.optString("key"), if (dark) 0xFF2C3140.toInt() else 0xFFFFFFFF.toInt()),
                utility = parseColor(obj.optString("utility"), if (dark) 0xFF222634.toInt() else 0xFFC4C8CE.toInt()),
                pressed = parseColor(obj.optString("pressed"), if (dark) 0xFF42495E.toInt() else 0xFFD9D9D9.toInt()),
                text = parseColor(obj.optString("text"), if (dark) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()),
                accent = parseColor(obj.optString("accent"), 0xFF2474F5.toInt()),
            )
        }

        fun defaultTemplate(dark: Boolean = false): CustomSkin = CustomSkin(
            id = "skin_${System.currentTimeMillis()}",
            name = if (dark) "夜空蓝" else "晴空蓝",
            dark = dark,
            board = if (dark) Color(0xFF141926).toArgb() else Color(0xFFE7EEF8).toArgb(),
            key = if (dark) Color(0xFF263044).toArgb() else Color(0xFFFFFFFF).toArgb(),
            utility = if (dark) Color(0xFF1D2436).toArgb() else Color(0xFFC5D4E8).toArgb(),
            pressed = if (dark) Color(0xFF3A4866).toArgb() else Color(0xFFD6E2F2).toArgb(),
            text = if (dark) Color(0xFFFFFFFF).toArgb() else Color(0xFF111827).toArgb(),
            accent = Color(0xFF2474F5).toArgb(),
        )
    }
}

object CustomSkinStore {
    private fun file(context: Context) = AtomicFile(File(context.filesDir, "custom_skins.json"))

    /** The saved skins, or none when the file cannot be read now. */
    fun load(context: Context): List<CustomSkin> =
        try { read(context) } catch (_: IOException) { emptyList() }

    /** Throws when a file is there but cannot be read; a damaged one is set aside first. */
    @Synchronized
    private fun read(context: Context): List<CustomSkin> {
        val source = file(context)
        val text = try {
            source.openRead().use { it.readBytes().decodeToString() }
        } catch (e: FileNotFoundException) {
            if (source.baseFile.exists()) throw e
            return emptyList()
        }
        return try {
            val arr = JSONArray(text)
            (0 until arr.length()).mapNotNull { CustomSkin.fromJson(arr.getJSONObject(it)) }
        } catch (_: JSONException) {
            val aside = File(context.filesDir, "custom_skins.json.damaged")
            if (!source.baseFile.renameTo(aside)) throw IOException("Could not set the damaged skin list aside")
            emptyList()
        }
    }

    @Synchronized
    fun save(context: Context, skins: List<CustomSkin>) {
        // Never write over a list that cannot be read.
        read(context)
        write(context, skins)
    }

    private fun write(context: Context, skins: List<CustomSkin>) {
        val arr = JSONArray()
        skins.forEach { arr.put(it.toJson()) }
        val target = file(context)
        val stream = target.startWrite()
        try {
            stream.write(arr.toString(2).toByteArray())
            target.finishWrite(stream)
        } catch (e: IOException) {
            target.failWrite(stream)
            throw e
        }
    }

    @Synchronized
    fun upsert(context: Context, skin: CustomSkin, previousId: String = skin.id): List<CustomSkin> {
        val list = read(context).filterNot { it.id == skin.id || it.id == previousId } + skin
        write(context, list)
        return list
    }

    @Synchronized
    fun delete(context: Context, id: String): List<CustomSkin> {
        val list = read(context).filterNot { it.id == id }
        write(context, list)
        return list
    }

    fun find(context: Context, id: String?): CustomSkin? =
        id?.takeIf { it.isNotEmpty() }?.let { target -> load(context).firstOrNull { it.id == target } }
}

/** Manages user-imported `.ttf` / `.otf` keyboard fonts (UIAlignmentPlan 4.5). */
object CustomFontStore {
    private fun dir(context: Context): File = File(context.filesDir, "custom_fonts").apply { mkdirs() }

    fun list(context: Context): List<String> =
        dir(context).listFiles()
            ?.filter { it.isFile && (it.name.endsWith(".ttf", true) || it.name.endsWith(".otf", true)) }
            ?.map { it.name }
            ?.sorted()
            .orEmpty()

    val systemFonts = mapOf("" to "系统默认字体", "system:sans" to "无衬线", "system:serif" to "衬线", "system:mono" to "等宽")

    /** KeyboardFontLibrary's limits: 64 MB a file, 10 fonts kept. */
    const val MAX_FONTS = 10
    const val MAX_FONT_BYTES = 64L * 1024 * 1024

    enum class ImportError(val message: String) {
        Unsupported("导入失败：请选择有效的 .ttf 或 .otf 字体文件"),
        TooLarge("字体文件不能超过 64 MB"),
        Full("最多保留 10 个字体，请先删除不需要的字体"),
    }
    class ImportFailure(val error: ImportError) : Exception(error.message)

    /** The saved file's name, or an [ImportFailure]. Serialized, so two
     *  imports neither pass the limit nor take the same name. */
    @Synchronized
    fun importFont(context: Context, uri: Uri, displayName: String): Result<String> = runCatching {
        if (list(context).size >= MAX_FONTS) throw ImportFailure(ImportError.Full)
        val cleanName = displayName.replace(Regex("[^A-Za-z0-9._\\-\\u4e00-\\u9fff]"), "_")
            .let { if (it.endsWith(".ttf", true) || it.endsWith(".otf", true)) it else "$it.ttf" }
        val folder = dir(context)
        val temp = File.createTempFile("font-", ".tmp", folder)
        try {
            requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                temp.outputStream().use { output ->
                    val chunk = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val n = input.read(chunk)
                        if (n < 0) break
                        total += n
                        if (total > MAX_FONT_BYTES) throw ImportFailure(ImportError.TooLarge)
                        output.write(chunk, 0, n)
                    }
                }
            }
            Typeface.Builder(temp).build() ?: throw ImportFailure(ImportError.Unsupported)
            var target = File(folder, cleanName)
            var index = 1
            while (target.exists()) target = File(folder, "${index++}-$cleanName")
            check(temp.renameTo(target))
            target.name
        } finally {
            temp.delete()
        }
    }.recoverCatching { throw it as? ImportFailure ?: ImportFailure(ImportError.Unsupported) }

    @Synchronized
    fun delete(context: Context, fileName: String) {
        if (fileName in list(context)) File(dir(context), fileName).delete()
    }

    fun loadFontFamily(context: Context, fileName: String?): FontFamily? {
        when (fileName) {
            "system:sans" -> return FontFamily.SansSerif
            "system:serif" -> return FontFamily.Serif
            "system:mono" -> return FontFamily.Monospace
        }
        if (fileName.isNullOrBlank() || File(fileName).name != fileName) return null
        val file = File(dir(context), fileName)
        if (!file.isFile) return null
        return runCatching { FontFamily(Typeface.createFromFile(file)) }.getOrNull()
    }
}
