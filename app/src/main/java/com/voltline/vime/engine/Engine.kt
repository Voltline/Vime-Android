package com.voltline.vime.engine

import android.content.Context
import org.json.JSONObject
import java.io.File

enum class InputLanguage(val code: Int) { Chinese(0), Japanese(1) }
enum class KeyboardLayout(val code: Int) { Qwerty(0), NineKey(1) }

/** One change to the text field, in the order the engine gives them. */
sealed interface Edit {
    data class Insert(val text: String) : Edit
    data class Delete(val count: Int) : Edit
    data object Return : Edit
    data class Move(val offset: Int) : Edit
}

data class Candidate(val text: String, val note: String?, val index: Int = 0)

/** The keyboard state Vime's session reports (see EngineHost.swift). */
data class EngineState(
    val edits: List<Edit>,
    val composing: Boolean,
    val preedit: String,
    val candidates: List<Candidate>,
    val syllables: List<String>,
    val syllable: String?,
    val spaceTitle: String?,
    val enterTitle: String?,
    /** "chinese", "japanese" or "english": English is a mode inside either session. */
    val language: String = "chinese",
    val traditional: Boolean = false,
    /** The toolbar's script button (简/繁, あ/カ); null where there is none. */
    val mode: String? = null,
    val comma: String = "，",
    val period: String = "。",
    /** The reading of the last conversion, which ↶ reopens. */
    val reconvert: String? = null,
    /** Japanese: the part of the reading being converted, for 缩短/延长. */
    val range: String? = null,
) {
    val english: Boolean get() = language == "english"

    companion object {
        val empty = EngineState(emptyList(), false, "", emptyList(), emptyList(), null, null, null)

        fun parse(json: String): EngineState {
            val obj = JSONObject(json)
            val edits = obj.optJSONArray("edits")?.let { list ->
                List(list.length()) { list.getJSONObject(it) }.mapNotNull { e ->
                    when {
                        e.has("insert") -> Edit.Insert(e.getString("insert"))
                        e.has("delete") -> Edit.Delete(e.getInt("delete"))
                        e.has("return") -> Edit.Return
                        e.has("move") -> Edit.Move(e.getInt("move"))
                        else -> null
                    }
                }
            }.orEmpty()
            val candidates = obj.optJSONArray("candidates")?.let { list ->
                (0 until list.length()).mapNotNull { i ->
                    val item = list.getJSONObject(i)
                    val text = item.getString("text")
                    if (!GlyphSupport.canDisplayText(text)) null
                    else Candidate(text, if (item.has("note")) item.getString("note") else null, index = i)
                }
            }.orEmpty()
            val syllables = obj.optJSONArray("syllables")?.let { list -> List(list.length()) { list.getString(it) } }.orEmpty()
            return EngineState(
                edits, obj.optBoolean("composing"), obj.optString("preedit"), candidates, syllables,
                obj.optString("syllable").ifEmpty { null },
                obj.optString("space").ifEmpty { null }, obj.optString("enter").ifEmpty { null },
                obj.optString("language").ifEmpty { "chinese" }, obj.optBoolean("traditional"),
                obj.optString("mode").ifEmpty { null }, obj.optString("comma").ifEmpty { "，" },
                obj.optString("period").ifEmpty { "。" }, obj.optString("reconvert").ifEmpty { null },
                obj.optString("range").ifEmpty { null },
            )
        }
    }
}

/** Copies the keyboard's resources from the APK's assets to internal storage,
 *  once per data version; native code reads plain files. */
object EngineData {
    fun install(context: Context): File {
        val dir = File(context.filesDir, "engine")
        val version = context.assets.open("engine/VERSION").bufferedReader().use { it.readText().trim() }
        val marker = File(dir, "VERSION")
        if (marker.exists() && marker.readText().trim() == version) return dir
        dir.deleteRecursively()
        copy(context, "engine", dir)
        marker.writeText(version)
        return dir
    }

    private fun copy(context: Context, path: String, target: File) {
        val children = context.assets.list(path).orEmpty()
        if (children.isEmpty()) {
            target.parentFile?.mkdirs()
            context.assets.open(path).use { input -> target.outputStream().use { input.copyTo(it) } }
        } else {
            target.mkdirs()
            for (child in children) copy(context, "$path/$child", File(target, child))
        }
    }
}
