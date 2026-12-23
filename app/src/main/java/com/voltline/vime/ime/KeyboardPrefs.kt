package com.voltline.vime.ime

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import com.voltline.vime.engine.ChineseLayout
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
    private val appContext = context.applicationContext
    private val store: SharedPreferences = context.getSharedPreferences("keyboard", Context.MODE_PRIVATE)
    private val prefs = ArrayList<Pref<*>>()
    private val engineDefaults = LinkedHashMap<String, Boolean>()

    var theme by Pref({ KeyboardTheme.entries.getOrElse(getInt("theme", 0)) { KeyboardTheme.System } }) { putInt("theme", it.ordinal) }
    // Only the time the input view opened. Never store editor or input content.
    var lastKeyboardUse by Pref({ getLong("lastKeyboardUse", 0L) }) { putLong("lastKeyboardUse", it) }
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
    var keyboardHeightScale by Pref({ getFloat("keyboardHeightScale", 1f).coerceIn(HEIGHT_RANGE) }) {
        putFloat("keyboardHeightScale", it.coerceIn(HEIGHT_RANGE))
    }
    val heightSlider: Float get() = (keyboardHeightScale - HEIGHT_RANGE.start) / HEIGHT_SPAN
    fun adjustHeight(progress: Float) {
        val height = HEIGHT_RANGE.start + progress.coerceIn(0f, 1f) * HEIGHT_SPAN
        keyboardHeightScale = if (kotlin.math.abs(height - 1f) <= 0.025f) 1f else height
    }
    var keyCornerRadius by Pref({ getFloat("vime.keyCornerRadius", DEFAULT_RADIUS).coerceIn(0f, MAX_RADIUS) }) {
        putFloat("vime.keyCornerRadius", it.coerceIn(0f, MAX_RADIUS))
    }
    var roundedKeyboardTop by bool("roundedKeyboardTop", false)
    var previews by bool("previews", true)
    /** 英文句首自动大写 / 双空格句号. */
    var autoPairBrackets by bool("autoPairBrackets", true)
    var englishCompletion by bool("englishCompletion", true)
    var englishContractions by bool("englishContractions", false)
    var englishAutoCapitalize by bool("englishAutoCapitalize", false)
    var englishDoubleSpacePeriod by bool("englishDoubleSpacePeriod", false)
    /** 滑行输入 (vime.glideTyping): off by default, so the sideways caret swipe people know stays. */
    var glideTyping by bool("glideTyping", false)
    /** 首启引导是否已完成 (FirstLaunchView). */
    var hasCompletedOnboarding by bool("hasCompletedOnboarding", false)
    /** 当前启用的自定义皮肤 ID（空表示使用内置主题）. */
    var customSkinId by Pref({ getString("customSkinId", null) ?: "" }) { putString("customSkinId", it) }
    var skinRevision by Pref({ getInt("skinRevision", 0) }) { putInt("skinRevision", it) }
    /** 当前启用的自定义字体文件名（空表示使用系统默认字体）. */
    var customFontFile by Pref({ getString("customFontFile", null) ?: "" }) { putString("customFontFile", it) }
    // Missing on legacy installs. Keep the old font on both surfaces until edited.
    var candidateFontFile by Pref({
        getString("candidateFontFile", null) ?: getString("customFontFile", null).orEmpty()
    }) { putString("candidateFontFile", it) }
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
    var bottomRow by Pref({
        val raw = getString("bottomRow", null) ?: return@Pref KeyboardLayout.standard
        runCatching { KeyboardLayout.parse(org.json.JSONArray(raw)) }.getOrDefault(KeyboardLayout.standard)
    }) { row ->
        require(KeyboardLayout.valid(row))
        putString("bottomRow", org.json.JSONArray(row).toString())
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
    /** 工具栏按钮: ids of [ToolbarItems], left to right. */
    var toolbarItems: List<String>
        get() = toolbarItemsStored
        set(value) { toolbarItemsStored = ToolbarItems.normalized(value) }
    private var toolbarItemsStored by Pref({
        val raw = getString("toolbarItems", null) ?: return@Pref ToolbarItems.defaults
        runCatching {
            val arr = org.json.JSONArray(raw)
            ToolbarItems.normalized(List(arr.length()) { arr.getString(it) })
        }.getOrDefault(ToolbarItems.defaults)
    }) { list -> putString("toolbarItems", org.json.JSONArray(ToolbarItems.normalized(list)).toString()) }
    /** 设置图标: a small gear on the toolbar's V, off by default. */
    var brandGearBadge by bool("brandGearBadge", false)
    /** Off until turned on in the app, with its explanation (iOS's opt-in). */
    var clipboardHistory by bool("clipboardHistory", false)
    /** The language used last, which the keyboard opens in: 0 Chinese, 1 Japanese, 2 Korean. */
    var language by Pref({ getInt("language", 1) }) { putInt("language", it) }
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
    fun requestModelRetry() {
        store.edit().putString("neuralRetryID", java.util.UUID.randomUUID().toString()).apply()
    }

    /** Learning or interests were cleared: a running keyboard reads its options
     *  again when it next opens, since it learns nothing under the old clear. */
    fun noteLearningCleared() {
        store.edit().putString("learningRevision", java.util.UUID.randomUUID().toString()).apply()
    }

    var japaneseRanking by bool("japaneseRanking", true)
    var katakanaEnglish by engine("vime.katakanaEnglish", true)
    var koreanEnglish by engine("vime.koreanEnglish", true)
    var traditionalChineseTraditionalLayouts by engine("vime.traditionalChineseTraditionalLayouts", true)
    var japaneseNumberForms by engine("vime.japaneseNumberForms", false)
    var pinyinLookup by engine("vime.pinyinLookupInJapanese", true)
    var fullWidthSpace by engine("vime.fullWidthSpace", false)
    var fuzzyRetroflex by engine("vime.fuzzyRetroflex", false)
    var fuzzyNasal by engine("vime.fuzzyNasal", false)
    var fuzzyInitials by engine("vime.fuzzyInitials", false)
    var radicalLookup by engine("vime.chineseRadicalLookup", true)
    // 个性化: what Chinese input may learn beyond words. One switch sets all three.
    var personalSpelling by engine("vime.personalization.spelling", false)
    var personalCorrections by engine("vime.personalization.corrections", false)
    var personalInterests by engine("vime.personalization.semantic", false)
    var traditionalChinese by engine("vime.traditionalChinese", false)
    /** 繁体样式 台湾: Taiwan forms and words (软件 as 軟體, OpenCC s2twp) for
     *  全拼, 九宫格, 双拼 and 五笔; 注音 is in Taiwan forms either way. */
    var taiwanTraditional by engine("vime.taiwanTraditional", false)
    /** 删除键滑动: up deletes character by character and left clears when
     *  true; left steps and up clears otherwise (iOS vime.deleteSwipeSwapped).
     *  Kept with the engine's settings so backups carry it under iOS's key. */
    var deleteSwipeSwapped by engine("vime.deleteSwipeSwapped", false)
    /** 句读点: 、。 ，． 、． ，。 */
    val chineseDateFormats = listOf("chinese", "hyphen", "slash")
    var chineseDateFormat by Pref({
        getString("vime.chineseDateFormat", null)?.takeIf { it in chineseDateFormats } ?: chineseDateFormats.first()
    }) { putString("vime.chineseDateFormat", it) }
    val chineseTimeFormats = listOf("colon", "chinese")
    var chineseTimeFormat by Pref({
        getString("vime.chineseTimeFormat", null)?.takeIf { it in chineseTimeFormats } ?: chineseTimeFormats.first()
    }) { putString("vime.chineseTimeFormat", it) }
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

    /** Local history only. Keep it out of settings backups. */
    var emojiRecents by Pref({
        runCatching {
            val values = org.json.JSONArray(getString("emojiRecents", null) ?: "[]")
            List(minOf(30, values.length())) { values.getString(it) }
        }.getOrDefault(emptyList())
    }) { putString("emojiRecents", org.json.JSONArray(it).toString()) }
        private set

    fun recordEmoji(value: String) {
        emojiRecents = listOf(value) + emojiRecents.filter { it != value }.take(29)
    }

    fun chooseEmojiTone(base: String, chosen: String) {
        if (emojiTones[base] == chosen) return
        emojiTones = emojiTones + (base to chosen)
    }

    /** Whether the Chinese layout has pinyin to rank; shape codes and 粤拼 have no model. */
    val chineseModelApplies: Boolean
        get() = chineseInputEnabled && ChineseLayout.of(layout).let { !it.shapeCode && it != ChineseLayout.Jyutping }

    /** 智能排序: Japanese and Chinese keep a stored value each; one switch shows either and sets both. */
    var smartRanking: Boolean
        get() = (japaneseInputEnabled && japaneseRanking) || (chineseModelApplies && chineseLanguageModel)
        set(value) {
            japaneseRanking = value
            chineseLanguageModel = value
            // A model paused by low memory starts again with the switch.
            if (value) requestModelRetry()
        }

    /** 个性化: on while any part is, as an earlier version may have left it. */
    var personalization: Boolean
        get() = personalSpelling || personalCorrections || personalInterests
        set(value) {
            personalSpelling = value
            personalCorrections = value
            personalInterests = value
        }

    /** One font for the keys and the candidates. Earlier versions chose the two
     *  apart; either choice shows here, so 标准 clears both. */
    var font: String
        get() = customFontFile.ifEmpty { candidateFontFile }
        set(value) {
            customFontFile = value
            candidateFontFile = value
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

    /** Portable settings only. Clipboard contents and device-specific file paths stay local. */
    fun exportBackupJson(): String {
        val obj = JSONObject()
            .put("format", "vime_android_settings_backup_v1")
            .put("appLanguage", appLanguage)
            .put("customSwipeSymbols", JSONObject(customSwipeSymbols))
            .put("bottomRow", org.json.JSONArray(bottomRow))
            .put("numberRailSymbols", org.json.JSONArray(numberRailSymbols))
            .put("toolbarItems", org.json.JSONArray(toolbarItems))
            .put("brandGearBadge", brandGearBadge)
            .put("theme", theme.ordinal)
            .put("keySound", keySound)
            .put("vime.keySound", keySoundScheme.rawValue)
            .put("haptic", haptic.toDouble())
            .put("vime.hapticPreset", hapticPreset.rawValue)
            .put("kanaLayout", kanaLayout)
            .put("nineKeyNumbers", nineKeyNumbers)
            .put("oneHanded", oneHanded)
            .put("keyboardHeightScale", keyboardHeightScale.toDouble())
            .put("vime.keyCornerRadius", keyCornerRadius.toDouble())
            .put("roundedKeyboardTop", roundedKeyboardTop)
            .put("previews", previews)
            .put("englishAutoCapitalize", englishAutoCapitalize)
            .put("glideTyping", glideTyping)
            .put("englishDoubleSpacePeriod", englishDoubleSpacePeriod)
            .put("language", language)
            .put("layout", layout)
            .put("chineseInputEnabled", chineseInputEnabled)
            .put("japaneseInputEnabled", japaneseInputEnabled)
            .put("koreanInputEnabled", koreanInputEnabled)
            .put("koreanTenKey", koreanTenKey)
            .put("shuangpinScheme", shuangpinScheme)
            .put("japaneseRanking", japaneseRanking)
            .put("japanesePunctuation", japanesePunctuation)
            .put("autoPairBrackets", autoPairBrackets)
            .put("englishCompletion", englishCompletion)
            .put("englishContractions", englishContractions)
            .put("chineseDateFormat", chineseDateFormat)
            .put("chineseTimeFormat", chineseTimeFormat)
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
        val file = JSONObject(raw)
        if (file.optString("format") == "vime-settings-backup") {
            val prepared = PortableSettings.prepare(raw, engineDefaults.keys)
            val values = decodeSettings(prepared.settings, engineDefaults.keys, chineseDateFormats, chineseTimeFormats)
            PortableSettings.mergeDictionaries(raw)
            restore(values, prepared.reset)
        } else {
            restore(decodeSettings(file, engineDefaults.keys, chineseDateFormats, chineseTimeFormats), emptySet())
        }
        true
    }.getOrDefault(false)

    private fun restore(values: Map<String, Any>, reset: Set<String>) {
        // Validate the full file first. A malformed late entry must not partially restore settings.
        val edit = store.edit()
        reset.forEach { edit.remove(it) }
        for ((key, value) in values) when (value) {
            is Boolean -> edit.putBoolean(key, value)
            is String -> edit.putString(key, value)
            is Int -> edit.putInt(key, value)
            is Float -> edit.putFloat(key, value)
            else -> error("Unsupported setting")
        }
        edit.apply()
        reload()
    }

    /** Resets all preferences back to factory defaults. */
    fun resetToDefaults() {
        // Reset turns history off. Apply the same deletion policy as the switch.
        ClipboardStore(appContext).use { it.clearAll() }
        store.edit().clear().apply()
        reload()
    }

    /** The engine's settings for `setPreferences`. */
    fun engineJSON(): String {
        val flags = JSONObject()
        for ((key, initial) in engineDefaults) flags.put(key, store.getBoolean(key, initial))
        flags.put("vime.pinyinLookupInJapanese", chineseInputEnabled && pinyinLookup)
        flags.put("vime.koreanEnglish", koreanEnglish && !koreanTenKey)
        for ((key, value) in FIXED_ENGINE_FLAGS) flags.put(key, value)
        val strings = JSONObject()
            .put("vime.candidateRanking", if (japaneseRanking) "languageModel" else "engine")
            .put("vime.japanesePunctuation", japanesePunctuation)
            .put("vime.chineseDateFormat", chineseDateFormat)
            .put("vime.chineseTimeFormat", chineseTimeFormat)
            .put("vime.shuangpinScheme", shuangpinScheme)
        // Android's zone ID is unambiguous. Swift Foundation can read CST as US Central.
        val zone = java.util.TimeZone.getDefault()
        return JSONObject().put("bool", flags).put("string", strings)
            .put("region", java.util.Locale.getDefault().country)
            .put("retry", store.getString("neuralRetryID", ""))
            // The engine ignores this; a new value makes the settings differ, so they are sent again.
            .put("learningRevision", store.getString("learningRevision", ""))
            .put("zoneID", zone.id).put("offsetSeconds", zone.getOffset(System.currentTimeMillis()) / 1000)
            .toString()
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
        val HEIGHT_RANGE = 0.85f..1.60f
        private val HEIGHT_SPAN = HEIGHT_RANGE.endInclusive - HEIGHT_RANGE.start
        const val DEFAULT_RADIUS = 6.2f
        /** How long a key preview stays after the finger lifts, in ms. */
        const val PREVIEW_DWELL_MS = 70
        /** Options earlier versions had. Values they stored, or a backup brings, no longer count. */
        internal val FIXED_ENGINE_FLAGS = mapOf(
            "vime.undoConversionOnBackspace" to false, "vime.correctionSpellingHints" to false,
            "vime.japaneseFullWidthSymbols" to true, "vime.chinesePunctuation" to true)
        const val MAX_RADIUS = 16f
        val DEFAULT_NUMBER_RAIL_SYMBOLS = listOf("+", "−", "×", "÷", "=", "%", ".", ",", "：", "￥", "$", "#", "@", "(", ")")
    }
}
