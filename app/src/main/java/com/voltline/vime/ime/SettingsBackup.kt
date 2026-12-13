package com.voltline.vime.ime

import com.voltline.vime.engine.shuangpinSchemes
import org.json.JSONObject

/** Allow only portable v1 keys. Unknown keys are ignored and missing keys keep their current value. */
internal fun decodeSettings(
    obj: JSONObject, engineKeys: Set<String>, dates: List<String>, times: List<String>,
): Map<String, Any> = buildMap {
    require(obj.get("format") == "vime_android_settings_backup_v1")
    for (key in listOf("keySound", "kanaLayout", "nineKeyNumbers", "previews", "autoPairBrackets", "prolongedKey",
        "englishCompletion", "englishContractions", "englishAutoCapitalize", "glideTyping", "englishDoubleSpacePeriod",
        "chineseInputEnabled", "japaneseInputEnabled", "koreanInputEnabled", "koreanTenKey",
        "japaneseRanking", "roundedKeyboardTop", "brandGearBadge")) {
        if (obj.has(key)) put(key, obj.get(key) as Boolean)
    }
    for ((key, range) in mapOf("theme" to KeyboardTheme.entries.indices, "oneHanded" to 0..2,
        "previewDwellMs" to 0..500, "language" to 0..2, "layout" to 0..7)) {
        if (obj.has(key)) put(key, (obj.get(key) as Int).also { require(it in range) })
    }
    for ((key, range) in mapOf("haptic" to 0f..1f, "keyboardHeightScale" to KeyboardPrefs.HEIGHT_RANGE,
        "vime.keyCornerRadius" to 0f..KeyboardPrefs.MAX_RADIUS)) {
        if (obj.has(key)) put(key, (obj.get(key) as Number).toFloat().coerceIn(range))
    }
    fun option(key: String, choices: List<String>, storedKey: String = key) {
        if (!obj.has(key)) return
        val value = obj.get(key) as String
        require(value in choices)
        put(storedKey, value)
    }
    option("appLanguage", listOf("system", "zh-Hans", "zh-Hant", "ja", "en", "ko"))
    option("vime.keySound", KeySoundScheme.entries.map { it.rawValue })
    option("vime.hapticPreset", HapticPreset.entries.map { it.rawValue })
    option("shuangpinScheme", shuangpinSchemes.map { it.first }, "vime.shuangpinScheme")
    option("japanesePunctuation", listOf("、。", "，．", "、．", "，。"), "vime.japanesePunctuation")
    option("chineseDateFormat", dates, "vime.chineseDateFormat")
    option("chineseTimeFormat", times, "vime.chineseTimeFormat")
    if (obj.has("engine")) {
        val flags = obj.getJSONObject("engine")
        for (key in engineKeys) if (flags.has(key)) put(key, flags.get(key) as Boolean)
    }
    if (obj.has("emojiTones")) {
        val tones = obj.getJSONObject("emojiTones")
        for (key in tones.keys()) require(tones.get(key) is String)
        put("vime.emojiTones", tones.toString())
    }
    if (obj.has("bottomRow")) {
        val row = obj.getJSONArray("bottomRow")
        KeyboardLayout.parse(row)
        put("bottomRow", row.toString())
    }
    if (obj.has("customSwipeSymbols")) {
        val swipes = obj.getJSONObject("customSwipeSymbols")
        for (key in swipes.keys()) require(key.length == 1 && key[0] in 'a'..'z' &&
            (swipes.get(key) == "" || KeyboardLayout.symbol(swipes.get(key) as String)))
        put("customSwipeSymbols", swipes.toString())
    }
    if (obj.has("toolbarItems")) {
        val items = obj.getJSONArray("toolbarItems")
        // Unknown ids from a newer version are ignored, as on iOS.
        put("toolbarItems", org.json.JSONArray(ToolbarItems.normalized(List(items.length()) { items.get(it) as String })).toString())
    }
    if (obj.has("numberRailSymbols")) {
        val rail = obj.getJSONArray("numberRailSymbols")
        val symbols = List(rail.length()) { rail.get(it) as String }
        require(symbols.size in 1..32 && symbols.distinct() == symbols && symbols.all(KeyboardLayout::symbol))
        put("numberRailSymbols", rail.toString())
    }
}
