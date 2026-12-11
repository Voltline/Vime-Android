package com.voltline.vime.ime

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import org.json.JSONObject
import kotlin.reflect.KProperty

/** The keyboard's own themes, as on iOS (系统 follows the system's light or dark). */
enum class KeyboardTheme(val title: String) { System("系统"), Sakura("樱花"), Ocean("海蓝"), Midnight("深夜") }

/** Settings shared by the app and the keyboard. Compose reads them as state;
 *  setting one saves it. The keyboard calls `reload` each time it opens, so
 *  what the app changed applies then, as on iOS. */
class KeyboardPrefs(context: Context) {
    private val store: SharedPreferences = context.getSharedPreferences("keyboard", Context.MODE_PRIVATE)
    private val prefs = ArrayList<Pref<*>>()
    private val engineDefaults = LinkedHashMap<String, Boolean>()

    var theme by Pref({ KeyboardTheme.entries.getOrElse(getInt("theme", 0)) { KeyboardTheme.System } }) { putInt("theme", it.ordinal) }
    var keySound by bool("keySound", true)
    /** 0 is off; iOS's default is 60%. */
    var haptic by Pref({ getFloat("haptic", 0.6f) }) { putFloat("haptic", it) }
    var kanaLayout by bool("kanaLayout", false)
    /** 数字布局: the nine-key number pad, or iOS's full number and symbol keys. */
    var nineKeyNumbers by bool("nineKeyNumbers", true)
    var previews by bool("previews", true)
    /** Off until turned on in the app, with its explanation (iOS's opt-in). */
    var clipboardHistory by bool("clipboardHistory", false)
    /** 0 Chinese, 1 Japanese. */
    var language by Pref({ getInt("language", 0) }) { putInt("language", it) }
    /** 0 全拼, 1 九键. */
    var layout by Pref({ getInt("layout", 0) }) { putInt("layout", it) }

    // The engine's settings, under iOS's keys and with iOS's defaults.
    var liveConversion by engine("vime.liveConversion", false)
    var phraseSuggestions by engine("vime.phraseSuggestions", true)
    var chineseLanguageModel by engine("vime.chineseLanguageModel", true)
    /** Japanese 智能排序 (iOS's vime.candidateRanking = languageModel). */
    var japaneseRanking by bool("japaneseRanking", true)
    var undoConversion by engine("vime.undoConversionOnBackspace", false)
    var pinyinLookup by engine("vime.pinyinLookupInJapanese", true)
    var fullWidthSpace by engine("vime.fullWidthSpace", false)
    var japaneseFullWidthSymbols by engine("vime.japaneseFullWidthSymbols", true)
    var fuzzyRetroflex by engine("vime.fuzzyRetroflex", false)
    var fuzzyNasal by engine("vime.fuzzyNasal", false)
    var fuzzyInitials by engine("vime.fuzzyInitials", false)
    var spellingHints by engine("vime.correctionSpellingHints", false)
    var radicalLookup by engine("vime.chineseRadicalLookup", true)
    var chinesePunctuation by engine("vime.chinesePunctuation", true)
    var traditionalChinese by engine("vime.traditionalChinese", false)
    /** 句读点: 、。 ，． 、． ，。 */
    var japanesePunctuation by Pref({ getString("vime.japanesePunctuation", null) ?: "、。" }) { putString("vime.japanesePunctuation", it) }

    /** Last chosen skin-tone variant per base emoji (KeyboardEmojiTones on iOS). */
    var emojiTones by Pref({
        val raw = getString("vime.emojiTones", null) ?: return@Pref emptyMap<String, String>()
        runCatching {
            val obj = JSONObject(raw)
            obj.keys().asSequence().associateWith { obj.getString(it) }
        }.getOrDefault(emptyMap())
    }) { map ->
        val obj = JSONObject()
        for ((k, v) in map) obj.put(k, v)
        putString("vime.emojiTones", obj.toString())
    }

    fun chooseEmojiTone(base: String, chosen: String) {
        if (emojiTones[base] == chosen) return
        emojiTones = emojiTones + (base to chosen)
    }

    /** Reads what the app saved since. */
    fun reload() = prefs.forEach { it.reload() }

    /** The engine's settings for `setPreferences`. */
    fun engineJSON(): String {
        val flags = JSONObject()
        for ((key, initial) in engineDefaults) flags.put(key, store.getBoolean(key, initial))
        val strings = JSONObject()
            .put("vime.candidateRanking", if (japaneseRanking) "languageModel" else "engine")
            .put("vime.japanesePunctuation", japanesePunctuation)
        return JSONObject().put("bool", flags).put("string", strings).toString()
    }

    private fun bool(key: String, initial: Boolean) = Pref({ getBoolean(key, initial) }) { putBoolean(key, it) }
    private fun engine(key: String, initial: Boolean): Pref<Boolean> {
        engineDefaults[key] = initial
        return bool(key, initial)
    }

    private inner class Pref<T>(private val read: SharedPreferences.() -> T, private val save: SharedPreferences.Editor.(T) -> Unit) {
        private val state = mutableStateOf(store.read())
        init { prefs += this }
        fun reload() { state.value = store.read() }
        operator fun getValue(owner: Any?, property: KProperty<*>): T = state.value
        operator fun setValue(owner: Any?, property: KProperty<*>, value: T) {
            state.value = value
            store.edit().apply { save(value) }.apply()
        }
    }
}
