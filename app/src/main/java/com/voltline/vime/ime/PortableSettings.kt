package com.voltline.vime.ime

import com.voltline.vime.engine.NativeEngine
import org.json.JSONArray
import org.json.JSONObject

/** The common .vimebackup format. The native layer owns plist and dictionary
 *  validation. Only the explicit mapping below may change Android preferences. */
object PortableSettings {
    // Same cap as the engine's KeyboardSettingsBackup.maximumBytes: iOS backups now carry learning.
    const val LIMIT = 32 * 1024 * 1024
    private val language = listOf("chinese", "japanese", "korean")
    private val layout = listOf("fullPinyin", "nineKey", "shuangpin", "bopomofo", "cangjie", "quick", "wubi", "jyutping")
    private val indexed = mapOf("language" to language, "layout" to layout, "oneHanded" to listOf("off", "left", "right"),
        "theme" to KeyboardTheme.entries.map { it.name.lowercase() })
    private val common = listOf("kanaLayout", "nineKeyNumbers", "previews", "autoPairBrackets", "prolongedKey",
        "englishCompletion", "englishContractions", "glideTyping", "chineseInputEnabled", "japaneseInputEnabled",
        "koreanInputEnabled", "koreanTenKey", "oneHanded", "theme", "emojiTones", "shuangpinScheme",
        "japanesePunctuation", "chineseDateFormat", "chineseTimeFormat", "vime.hapticPreset", "vime.keySound", "vime.keyCornerRadius")
        .associateWith { if (it.startsWith("vime.")) it else "vime.$it" } + mapOf(
            "language" to "vime.inputLanguage", "layout" to "vime.chineseLayout", "keySound" to "vime.sound",
            "haptic" to "vime.hapticIntensity", "keyboardHeightScale" to "vime.heightFactor",
            "previewDwellMs" to "vime.previewHold", "japaneseRanking" to "vime.candidateRanking",
            "englishAutoCapitalize" to "vime.autoCapitalize", "englishDoubleSpacePeriod" to "vime.doubleSpacePeriod",
            "numberRailSymbols" to "vime.numberSymbols", "toolbarItems" to "vime.toolbarItems",
            "brandGearBadge" to "vime.brandGearBadge")
    private val prefixed = setOf("emojiTones", "shuangpinScheme", "japanesePunctuation", "chineseDateFormat", "chineseTimeFormat")

    fun export(prefs: KeyboardPrefs): String {
        val local = JSONObject(prefs.exportBackupJson())
        val settings = local.getJSONObject("engine")
        for ((name, shared) in common) {
            val value = when (name) {
                in indexed -> indexed.getValue(name)[local.getInt(name)]
                "previewDwellMs" -> local.getInt(name) / 1000.0
                "japaneseRanking" -> if (local.getBoolean(name)) "languageModel" else "engine"
                else -> local.get(name)
            }
            settings.put(shared, value)
        }
        settings.put("vime.keyLayout", JSONObject().put("version", 1)
            .put("bottomRow", local.getJSONArray("bottomRow")).put("swipeSymbols", local.getJSONObject("customSwipeSymbols")))
        val archive = JSONObject(NativeEngine.call("settingsArchive", 0, settings.toString()))
        check(archive.getString("format") == "vime-settings-backup")
        return archive.put("androidAppLanguage", local.getString("appLanguage"))
            .put("androidRoundedKeyboardTop", local.getBoolean("roundedKeyboardTop")).toString()
            .also { check(it.toByteArray().size <= LIMIT) }
    }

    internal data class Prepared(val settings: JSONObject, val reset: Set<String>)

    internal fun prepare(raw: String, engineKeys: Set<String>): Prepared {
        require(raw.toByteArray().size <= LIMIT)
        val file = JSONObject(raw)
        val decoded = JSONObject(NativeEngine.call("settingsArchive", 1, raw))
        val settings = decoded.getJSONObject("settings")
        val defaults = decoded.getJSONArray("defaults")
        val reset = List(defaults.length()) { defaults.getString(it) }.toSet()
        val remove = mutableSetOf<String>()
        val local = JSONObject().put("format", "vime_android_settings_backup_v1")
        if (file.has("androidAppLanguage")) local.put("appLanguage", file.get("androidAppLanguage"))
        if (file.has("androidRoundedKeyboardTop")) local.put("roundedKeyboardTop", file.get("androidRoundedKeyboardTop"))
        for ((name, shared) in common) {
            if (shared in reset) remove.add(if (name in prefixed) shared else name)
            if (!settings.has(shared)) continue
            val rawValue = settings.get(shared)
            val value = when (name) {
                in indexed -> indexed.getValue(name).indexOf(rawValue as String).also { require(it >= 0) }
                "previewDwellMs" -> Math.round((rawValue as Number).toDouble() * 1000).coerceIn(0, 500).toInt()
                "japaneseRanking" -> {
                    require(rawValue == "languageModel" || rawValue == "engine")
                    rawValue == "languageModel"
                }
                else -> rawValue
            }
            local.put(name, value)
        }
        if ("vime.keyLayout" in reset) remove.addAll(listOf("bottomRow", "customSwipeSymbols"))
        if (settings.has("vime.keyLayout")) {
            val keys = settings.getJSONObject("vime.keyLayout")
            local.put("bottomRow", if (keys.has("bottomRow")) keys.getJSONArray("bottomRow") else JSONArray(KeyboardLayout.standard))
            local.put("customSwipeSymbols", if (keys.has("swipeSymbols")) keys.getJSONObject("swipeSymbols") else JSONObject())
        }
        val engine = JSONObject()
        for (key in engineKeys) {
            if (key in reset) remove.add(key)
            if (settings.has(key)) engine.put(key, settings.get(key))
        }
        return Prepared(local.put("engine", engine), remove)
    }

    internal fun mergeDictionaries(raw: String) {
        check(JSONObject(NativeEngine.call("settingsArchive", 2, raw)).has("settings"))
    }
}
