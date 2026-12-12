package com.voltline.vime.ime

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import org.json.JSONObject
import kotlin.reflect.KProperty

/** The keyboard's own themes, as on iOS (系统 follows the system's light or dark). */
enum class KeyboardTheme(val title: String) { System("系统"), Sakura("樱花"), Ocean("海蓝"), Midnight("深夜") }

/** KeySoundScheme (iOS vime.keySound): system click or one of 5 bundled WAV packs. */
enum class KeySoundScheme(val rawValue: String, val title: String) {
    System("system", "系统"),
    Mechanical("mechanical", "机械"),
    Typewriter("typewriter", "打字机"),
    Wooden("wooden", "木质"),
    Bubble("bubble", "泡泡"),
    Soft("soft", "柔和");

    companion object {
        fun fromRaw(raw: String?): KeySoundScheme = entries.firstOrNull { it.rawValue == raw } ?: System
    }
}

/** HapticPreset (iOS vime.hapticPreset): tactile feel scaled by the haptic intensity slider. */
enum class HapticPreset(val rawValue: String, val title: String) {
    Standard("standard", "默认"),
    Crisp("crisp", "清脆"),
    Soft("soft", "柔和"),
    Heavy("heavy", "厚重"),
    Light("light", "轻点"),
    Double("double", "双击感");

    companion object {
        fun fromRaw(raw: String?): HapticPreset = entries.firstOrNull { it.rawValue == raw } ?: Standard
    }
}

/** Settings shared by the app and the keyboard. Compose reads them as state;
 *  setting one saves it. The keyboard calls `reload` each time it opens, so
 *  what the app changed applies then, as on iOS. */
class KeyboardPrefs(context: Context) {
    private val store: SharedPreferences = context.getSharedPreferences("keyboard", Context.MODE_PRIVATE)
    private val prefs = ArrayList<Pref<*>>()
    private val engineDefaults = LinkedHashMap<String, Boolean>()

    var theme by Pref({ KeyboardTheme.entries.getOrElse(getInt("theme", 0)) { KeyboardTheme.System } }) { putInt("theme", it.ordinal) }
    var keySound by bool("keySound", true)
    /** Key sound scheme (iOS key: vime.keySound). */
    var keySoundScheme by Pref({ KeySoundScheme.fromRaw(getString("vime.keySound", null)) }) { putString("vime.keySound", it.rawValue) }
    /** 0 is off; iOS's default is 60%. */
    var haptic by Pref({ getFloat("haptic", 0.6f) }) { putFloat("haptic", it) }
    /** Haptic style preset (iOS key: vime.hapticPreset). */
    var hapticPreset by Pref({ HapticPreset.fromRaw(getString("vime.hapticPreset", null)) }) { putString("vime.hapticPreset", it.rawValue) }
    var kanaLayout by bool("kanaLayout", false)
    /** 数字布局: the nine-key number pad, or iOS's full number and symbol keys. */
    var nineKeyNumbers by bool("nineKeyNumbers", true)
    /** 单手模式: 0 关闭, 1 靠左, 2 靠右 (KeyboardView+OneHanded). */
    var oneHanded by Pref({ getInt("oneHanded", 0).coerceIn(0, 2) }) { putInt("oneHanded", it.coerceIn(0, 2)) }
    /** 键盘高度缩放: 0.85..1.20, default 1.0 (KeyboardHeightEditor). */
    var keyboardHeightScale by Pref({ getFloat("keyboardHeightScale", 1.0f).coerceIn(0.85f, 1.20f) }) {
        putFloat("keyboardHeightScale", it.coerceIn(0.85f, 1.20f))
    }
    var previews by bool("previews", true)
    /** 按键预览停留时间 (ms): 0..500, default 60. */
    var previewDwellMs by Pref({ getInt("previewDwellMs", 60).coerceIn(0, 500) }) { putInt("previewDwellMs", it.coerceIn(0, 500)) }
    /** 英文句首自动大写 / 双空格句号. */
    var englishAutoCapitalize by bool("englishAutoCapitalize", true)
    var englishDoubleSpacePeriod by bool("englishDoubleSpacePeriod", true)
    /** 滑行输入 (vime.glideTyping): off by default, so the sideways caret swipe people know stays. */
    var glideTyping by bool("glideTyping", false)
    /** 首启引导是否已完成 (FirstLaunchView). */
    var hasCompletedOnboarding by bool("hasCompletedOnboarding", false)
    /** 当前启用的自定义皮肤 ID（空表示使用内置主题）. */
    var customSkinId by Pref({ getString("customSkinId", null) ?: "" }) { putString("customSkinId", it) }
    /** 当前启用的自定义字体文件名（空表示使用系统默认字体）. */
    var customFontFile by Pref({ getString("customFontFile", null) ?: "" }) { putString("customFontFile", it) }
    /** 主 App 界面语言代码 ("system", "zh-Hans", "zh-Hant", "ja", "en", "ko"). */
    var appLanguage by Pref({ getString("appLanguage", null) ?: "system" }) { putString("appLanguage", it) }
    /** 用户自定义的 26 键上滑符号映射. */
    var customSwipeSymbols by Pref({
        val raw = getString("customSwipeSymbols", null) ?: return@Pref emptyMap<String, String>()
        runCatching {
            val obj = JSONObject(raw)
            obj.keys().asSequence().associateWith { obj.getString(it) }
        }.getOrDefault(emptyMap())
    }) { map ->
        val obj = JSONObject()
        for ((k, v) in map) obj.put(k, v)
        putString("customSwipeSymbols", obj.toString())
    }
    /** 数字左栏符号列表. */
    var numberRailSymbols by Pref({
        val raw = getString("numberRailSymbols", null) ?: return@Pref DEFAULT_NUMBER_RAIL_SYMBOLS
        runCatching {
            val arr = org.json.JSONArray(raw)
            List(arr.length()) { arr.getString(it) }.ifEmpty { DEFAULT_NUMBER_RAIL_SYMBOLS }
        }.getOrDefault(DEFAULT_NUMBER_RAIL_SYMBOLS)
    }) { list ->
        val arr = org.json.JSONArray()
        list.forEach { arr.put(it) }
        putString("numberRailSymbols", arr.toString())
    }
    /** Off until turned on in the app, with its explanation (iOS's opt-in). */
    var clipboardHistory by bool("clipboardHistory", false)
    /** The language the keyboard opens in: 0 Chinese, 1 Japanese, 2 Korean. */
    var language by Pref({ getInt("language", 0) }) { putInt("language", it) }
    /** The Chinese layout (ChineseLayout.code): 0 全拼, 1 九键, 2 双拼, 3 注音, 4 仓颉, 5 速成, 6 五笔, 7 粤拼. */
    var layout by Pref({ getInt("layout", 0) }) { putInt("layout", it) }
    /** The input methods turned on (iOS's vime.*InputEnabled). One always stays on. */
    var chineseInputEnabled by bool("chineseInputEnabled", true)
    var japaneseInputEnabled by bool("japaneseInputEnabled", true)
    /** Off by default, as on iOS: the Korean lexicon loads only once it is on. */
    var koreanInputEnabled by bool("koreanInputEnabled", false)
    /** 天地人 instead of 2-beolsik. */
    var koreanTenKey by bool("koreanTenKey", false)
    /** The 双拼 scheme (ShuangpinScheme's raw value). */
    var shuangpinScheme by Pref({ getString("vime.shuangpinScheme", null) ?: "flypy" }) { putString("vime.shuangpinScheme", it) }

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

    /** The languages turned on, in iOS's order (KeyboardView.enabledPrimaryLanguages).
     *  Japanese counts as on while nothing else is, so one always stays. */
    val enabledLanguages: List<com.voltline.vime.engine.InputLanguage>
        get() {
            val on = buildList {
                if (japaneseInputEnabled || (!chineseInputEnabled && !koreanInputEnabled)) add(com.voltline.vime.engine.InputLanguage.Japanese)
                if (chineseInputEnabled) add(com.voltline.vime.engine.InputLanguage.Chinese)
                if (koreanInputEnabled) add(com.voltline.vime.engine.InputLanguage.Korean)
            }
            return on
        }

    /** The stored opening language while it is on, else the first one on. */
    val openingLanguage: com.voltline.vime.engine.InputLanguage
        get() {
            val stored = com.voltline.vime.engine.InputLanguage.entries.firstOrNull { it.code == language }
            return if (stored != null && stored in enabledLanguages) stored else enabledLanguages.first()
        }

    /** Reads what the app saved since. */
    fun reload() = prefs.forEach { it.reload() }

    /** Exports all user settings (excluding ephemeral clipboard history) as JSON for backup. */
    fun exportBackupJson(): String {
        val obj = JSONObject()
            .put("format", "vime_android_settings_backup_v1")
            .put("theme", theme.ordinal)
            .put("keySound", keySound)
            .put("vime.keySound", keySoundScheme.rawValue)
            .put("haptic", haptic.toDouble())
            .put("vime.hapticPreset", hapticPreset.rawValue)
            .put("kanaLayout", kanaLayout)
            .put("nineKeyNumbers", nineKeyNumbers)
            .put("oneHanded", oneHanded)
            .put("keyboardHeightScale", keyboardHeightScale.toDouble())
            .put("previews", previews)
            .put("previewDwellMs", previewDwellMs)
            .put("englishAutoCapitalize", englishAutoCapitalize)
            .put("glideTyping", glideTyping)
            .put("englishDoubleSpacePeriod", englishDoubleSpacePeriod)
            .put("clipboardHistory", clipboardHistory)
            .put("language", language)
            .put("layout", layout)
            .put("chineseInputEnabled", chineseInputEnabled)
            .put("japaneseInputEnabled", japaneseInputEnabled)
            .put("koreanInputEnabled", koreanInputEnabled)
            .put("koreanTenKey", koreanTenKey)
            .put("shuangpinScheme", shuangpinScheme)
            .put("japaneseRanking", japaneseRanking)
            .put("japanesePunctuation", japanesePunctuation)
        val engine = JSONObject()
        for ((key, initial) in engineDefaults) engine.put(key, store.getBoolean(key, initial))
        obj.put("engine", engine)
        val tones = JSONObject()
        for ((k, v) in emojiTones) tones.put(k, v)
        obj.put("emojiTones", tones)
        return obj.toString(2)
    }

    /** Restores settings from a JSON backup exported by [exportBackupJson]. */
    fun importBackupJson(raw: String): Boolean = runCatching {
        val obj = JSONObject(raw)
        if (obj.optString("format") != "vime_android_settings_backup_v1") return false
        if (obj.has("theme")) theme = KeyboardTheme.entries.getOrElse(obj.getInt("theme")) { KeyboardTheme.System }
        if (obj.has("keySound")) keySound = obj.getBoolean("keySound")
        if (obj.has("vime.keySound")) keySoundScheme = KeySoundScheme.fromRaw(obj.getString("vime.keySound"))
        if (obj.has("haptic")) haptic = obj.getDouble("haptic").toFloat().coerceIn(0f, 1f)
        if (obj.has("vime.hapticPreset")) hapticPreset = HapticPreset.fromRaw(obj.getString("vime.hapticPreset"))
        if (obj.has("kanaLayout")) kanaLayout = obj.getBoolean("kanaLayout")
        if (obj.has("nineKeyNumbers")) nineKeyNumbers = obj.getBoolean("nineKeyNumbers")
        if (obj.has("oneHanded")) oneHanded = obj.getInt("oneHanded").coerceIn(0, 2)
        if (obj.has("keyboardHeightScale")) keyboardHeightScale = obj.getDouble("keyboardHeightScale").toFloat().coerceIn(0.85f, 1.20f)
        if (obj.has("previews")) previews = obj.getBoolean("previews")
        if (obj.has("previewDwellMs")) previewDwellMs = obj.getInt("previewDwellMs").coerceIn(0, 500)
        if (obj.has("englishAutoCapitalize")) englishAutoCapitalize = obj.getBoolean("englishAutoCapitalize")
        if (obj.has("glideTyping")) glideTyping = obj.getBoolean("glideTyping")
        if (obj.has("englishDoubleSpacePeriod")) englishDoubleSpacePeriod = obj.getBoolean("englishDoubleSpacePeriod")
        if (obj.has("clipboardHistory")) clipboardHistory = obj.getBoolean("clipboardHistory")
        if (obj.has("language")) language = obj.getInt("language").coerceIn(0, 2)
        if (obj.has("layout")) layout = obj.getInt("layout").coerceIn(0, 7)
        if (obj.has("chineseInputEnabled")) chineseInputEnabled = obj.getBoolean("chineseInputEnabled")
        if (obj.has("japaneseInputEnabled")) japaneseInputEnabled = obj.getBoolean("japaneseInputEnabled")
        if (obj.has("koreanInputEnabled")) koreanInputEnabled = obj.getBoolean("koreanInputEnabled")
        if (obj.has("koreanTenKey")) koreanTenKey = obj.getBoolean("koreanTenKey")
        if (obj.has("shuangpinScheme")) shuangpinScheme = obj.getString("shuangpinScheme")
        if (obj.has("japaneseRanking")) japaneseRanking = obj.getBoolean("japaneseRanking")
        if (obj.has("japanesePunctuation")) japanesePunctuation = obj.getString("japanesePunctuation")
        obj.optJSONObject("engine")?.let { eng ->
            val edit = store.edit()
            for (key in engineDefaults.keys) {
                if (eng.has(key)) edit.putBoolean(key, eng.getBoolean(key))
            }
            edit.apply()
        }
        obj.optJSONObject("emojiTones")?.let { t ->
            val map = LinkedHashMap<String, String>()
            t.keys().forEach { k -> map[k] = t.getString(k) }
            emojiTones = map
        }
        reload()
        true
    }.getOrDefault(false)

    /** Resets all preferences back to factory defaults. */
    fun resetToDefaults() {
        store.edit().clear().apply()
        reload()
    }

    /** The engine's settings for `setPreferences`. */
    fun engineJSON(): String {
        val flags = JSONObject()
        for ((key, initial) in engineDefaults) flags.put(key, store.getBoolean(key, initial))
        val strings = JSONObject()
            .put("vime.candidateRanking", if (japaneseRanking) "languageModel" else "engine")
            .put("vime.japanesePunctuation", japanesePunctuation)
            .put("vime.shuangpinScheme", shuangpinScheme)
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

    companion object {
        val DEFAULT_NUMBER_RAIL_SYMBOLS = listOf("+", "−", "×", "÷", "=", "%", ".", ",", "：", "￥", "$", "#", "@", "(", ")")
    }
}
