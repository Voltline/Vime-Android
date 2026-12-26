package com.voltline.vime.engine

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream

/** The keyboard's primary languages (iOS's KeyboardInputLanguage without
 *  English, which is a mode inside each). `glyph` names it on the language key. */
enum class InputLanguage(val code: Int, val glyph: String, val title: String) {
    Chinese(0, "中", "中文"), Japanese(1, "あ", "日语"), Korean(2, "한", "韩语"),
}

/** ChineseKeyboardLayout, by the codes EngineHost.setMode takes. 0 and 1
 *  keep the values the earlier 全拼 / 九键 setting stored. */
enum class ChineseLayout(val code: Int, val title: String, val detail: String, val traditionalByDefault: Boolean = false) {
    FullPinyin(0, "全拼", "按字母拼出完整拼音"),
    NineKey(1, "九宫格", "用数字键输入拼音"),
    Shuangpin(2, "双拼", "每字两键，声母一键、韵母一键"),
    Bopomofo(3, "注音", "大千排列，默认繁体", true),
    Cangjie(4, "仓颉", "仓颉五代，按字形取码，默认繁体", true),
    Quick(5, "速成", "取仓颉首尾两码，默认繁体", true),
    Wubi(6, "五笔", "五笔字型 86 版，z 加拼音反查"),
    Jyutping(7, "粤拼", "粤语拼音，默认港式繁体", true);

    /** 仓颉, 速成 and 五笔 show roots on the letter keys. */
    val shapeCode: Boolean get() = this == Cangjie || this == Quick || this == Wubi

    companion object {
        fun of(code: Int) = entries.firstOrNull { it.code == code } ?: FullPinyin
    }
}

/** ShuangpinScheme's raw values and names (KeyboardInputMethodsView). */
val shuangpinSchemes = listOf("flypy" to "小鹤双拼", "ziranma" to "自然码", "mspy" to "微软双拼",
    "sogou" to "搜狗双拼", "abc" to "智能 ABC", "pyjj" to "拼音加加")

/** One change to the text field, in the order the engine gives them. */
sealed interface Edit {
    data class Insert(val text: String) : Edit
    data class Delete(val count: Int) : Edit
    data object Return : Edit
    data class Move(val offset: Int) : Edit
}

/** A candidate as EngineHost.encode gives it: `note` is shown under the
 *  text (a meaning or a suggested reading), `ruby` above it (the reading of
 *  a word found by its Mandarin reading, like furigana). */
data class Candidate(
    val text: String,
    val note: String?,
    val index: Int = 0,
    val ruby: String? = null,
    val suggestion: Boolean = false,
    val correction: Boolean = false,
    /** A late correction replaced this lead: its id and the changed characters. */
    val lateId: Int? = null,
    val lateChanged: List<Int> = emptyList(),
) {
    companion object {
        /** One item of a "candidates" list, or null when the font cannot draw it. */
        fun parse(item: JSONObject, index: Int): Candidate? {
            val text = item.getString("text")
            if (!GlyphSupport.canDisplayText(text)) return null
            val ruby = item.optString("ruby").ifEmpty { null }
            val late = item.optJSONObject("late")
            return Candidate(
                text, item.optString("note").ifEmpty { null }, index, ruby,
                item.optBoolean("suggestion"), item.optBoolean("correction"),
                late?.optInt("id"), late?.optJSONArray("changed")?.let { a -> List(a.length()) { a.getInt(it) } }.orEmpty(),
            )
        }
    }
}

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
    /** What the ー key types in this session (KeyboardInputTraits.prolongedInput). */
    val prolonged: String? = null,
    /** Digits on the number page go into the composition (数字转汉字). */
    val convertsNumbers: Boolean = false,
    /** Number-page symbols that join the composition while typing. */
    val compositionSymbols: Set<String> = emptySet(),
    /** The Chinese layout in use (ChineseKeyboardLayout's raw value). */
    val chineseLayout: String = "fullPinyin",
    /** Suggested corrections that respell the input. */
    val correctedSyllables: Set<String> = emptySet(),
    /** The candidates are the previous input's, shown until the new ones arrive. */
    val stale: Boolean = false,
    val suppressEnglish: Boolean = false,
    val numberForms: List<String> = emptyList(),
    /** Where the caret stands in `preedit` (UTF-16) when not at its end; null at the end. */
    val caret: Int? = null,
    /** 26-key full pinyin takes a glide: one word a gesture (ChineseInputSession.acceptsPinyinGlide). */
    val pinyinGlide: Boolean = false,
    /** A glide is still being decoded; its letters may not be in `preedit` yet. */
    val glidePending: Boolean = false,
) {
    val english: Boolean get() = language == "english"

    companion object {
        val empty = EngineState(emptyList(), false, "", emptyList(), emptyList(), null, null, null)

        private fun strings(list: org.json.JSONArray?): List<String> =
            list?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty()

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
                (0 until list.length()).mapNotNull { i -> Candidate.parse(list.getJSONObject(i), i) }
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
                obj.optString("prolonged").ifEmpty { null }, obj.optBoolean("convertsNumbers"),
                strings(obj.optJSONArray("compositionSymbols")).toSet(),
                obj.optString("chineseLayout").ifEmpty { "fullPinyin" },
                strings(obj.optJSONArray("correctedSyllables")).toSet(),
                obj.optBoolean("stale"),
                obj.optBoolean("suppressEnglish"),
                strings(obj.optJSONArray("numberForms")).distinct(),
                if (obj.has("caret")) obj.getInt("caret") else null,
                obj.optBoolean("pinyinGlide"),
                obj.optBoolean("glidePending"),
            )
        }
    }
}

/** Copies the keyboard's resources from the APK's assets to internal storage,
 *  once per data version; native code reads plain files. */
object EngineData {
    @Synchronized
    fun install(context: Context): File {
        val dir = File(context.filesDir, "engine")
        // "synced" also copies again over what an earlier version may have left half written.
        val version = context.assets.open("engine/VERSION").bufferedReader().use { it.readText().trim() } + " synced"
        val marker = File(dir, "VERSION")
        if (marker.exists() && marker.readText().trim() == version) return dir
        dir.deleteRecursively()
        val files = mutableListOf<File>()
        copy(context, "engine", dir, files)
        // On storage before the marker says so: a restart in between would leave empty files for good.
        for (file in files) FileInputStream(file).use { it.fd.sync() }
        marker.writeText(version)
        return dir
    }

    private fun copy(context: Context, path: String, target: File, files: MutableList<File>) {
        val children = context.assets.list(path).orEmpty()
        if (children.isEmpty()) {
            target.parentFile?.mkdirs()
            context.assets.open(path).use { input -> target.outputStream().use { input.copyTo(it) } }
            files += target
        } else {
            target.mkdirs()
            for (child in children) copy(context, "$path/$child", File(target, child), files)
        }
    }
}
