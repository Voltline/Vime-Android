package com.voltline.vime.keyboard

import com.voltline.vime.ime.KeySound
import com.voltline.vime.ime.KeyboardController
import com.voltline.vime.ime.Panel

internal fun tabletLetterHint(c: KeyboardController, letter: Char): String {
    val raw = com.voltline.vime.ime.KeyboardLayout.swipeDefaults.getValue(letter.toString())
    if (raw in listOf("“", "”", "·", "…") && (c.state.english || c.koreanLetters))
        return mapOf("“" to "\"", "”" to "'", "·" to "&", "…" to "*").getValue(raw)
    if (c.state.language == "chinese" && c.prefs.chinesePunctuation)
        return mapOf(":" to "：", ";" to "；", "(" to "（", ")" to "）", "~" to "～",
            "?" to "？", "!" to "！", "…" to "……")[raw] ?: raw
    if (c.state.language == "japanese" && c.prefs.japaneseFullWidthSymbols)
        return when (raw) {
            "~" -> "〜"
            "·" -> "・"
            in listOf("-", "/", ":", ";", "(", ")", "@", "#", "?", "!") -> (raw[0] + 0xfee0).toString()
            else -> raw
        }
    return raw
}

/** KeyboardView+PadLayout. Each row is laid out by weight on the existing
 *  coordinate system, so hit testing and swipe paths use its actual key bounds. */
internal fun tabletPlane(c: KeyboardController, full: Boolean): List<Placed> {
    val numeric = c.panel == Panel.Numbers
    val phonetic = !numeric && c.usesBopomofo && c.layoutKeys.bopomofo.size == 4
    val state = c.state
    val chinese = state.language == "chinese" && c.prefs.chinesePunctuation
    val japanese = state.language == "japanese"
    val wide = japanese && c.prefs.japaneseFullWidthSymbols
    val rows = mutableListOf<List<Pair<KeySpec, Float>>>()
    val phone = qwertyPlane(c, tablet = true, full = full).map { it.spec }
    val letters = phone.filter { it.letter != null }.associateBy { it.letter }
    fun KeySpec.w(units: Float = 1f) = this to units
    fun keys(text: String) = text.map { letters.getValue(it).w() }
    val back = backspace(c, 0f, 0f, 0f, 0f).spec.w(1.5f)
    val enter = returnKey(c, 0f, 0f, 0f, 0f).spec
    val language = languageKey(c, 0f, 0f, 0f, 0f).spec
    val shift = phone.first { it.icon in listOf(KeyIcon.Shift, KeyIcon.ShiftOn, KeyIcon.CapsLock) }
    val tab = KeySpec(label = "⇥", accessibilityLabel = "制表符", utility = true) { c.literal("\t") }.w(1.5f)
    val symbols = KeySpec(label = "符号", utility = true, fontSize = 15f) { c.open(Panel.Symbols) }
    val page = KeySpec(label = if (c.numberSymbols) "123" else "#+=", utility = true, fontSize = 15f) { c.toggleNumberSymbols() }
    fun pair(base: String, alt: String? = null): KeySpec {
        val active = if (alt != null && c.shifted) alt else base
        return KeySpec(label = active, hint = alt, pullDown = true, fontSize = 18f,
            holds = c.catalogs?.symbolVariants?.get(base).orEmpty(), onHold = { c.literal(it) },
            onSwipeUp = alt?.let { { c.tabletSymbol(it) } }) { c.tabletSymbol(active) }
    }
    val table = "`1234567890-=[]\\;',./".zip("~!@#\$%^&*()_+{}|:\"<>?").associate {
        it.first to (it.first.toString() to it.second.toString())
    }.toMutableMap()
    if (chinese) table.putAll(mapOf('`' to ("·" to "～"), '1' to ("1" to "！"), '4' to ("4" to "¥"),
        '6' to ("6" to "……"), '9' to ("9" to "（"), '0' to ("0" to "）"), '-' to ("-" to "——"),
        '[' to ("【" to "「"), ']' to ("】" to "」"), '\\' to ("、" to "|"), ';' to ("；" to "："),
        '\'' to ("‘" to "“"), ',' to ("，" to "《"), '.' to ("。" to "》"), '/' to ("/" to "？")))
    if (japanese) {
        if (wide) table.replaceAll { key, entry ->
            val base = if (key.isDigit() || key == '\'') key else key + 0xfee0
            base.toString() to if (key == '\'') "\"" else (entry.second.single() + 0xfee0).toString()
        }
        table.putAll(mapOf('-' to ("ー" to if (wide) "＿" else "_"), '[' to ("「" to if (wide) "『" else "{"),
            ']' to ("」" to if (wide) "』" else "}"), '\\' to (if (wide) "￥" to "｜" else "¥" to "|"),
            ',' to (state.comma to if (wide) "＜" else "<"), '.' to (state.period to if (wide) "＞" else ">"),
            '/' to ("・" to if (wide) "？" else "?")))
    }
    fun punctuation(text: String) = text.map {
        val (base, alt) = table.getValue(it)
        pair(base, alt).w()
    }
    if (full && !phonetic) rows += punctuation("`1234567890-=") + back
    val bang = if (chinese || wide) "！" else "!"
    val question = if (chinese || wide) "？" else "?"
    when {
        numeric -> {
            val punctuation = when {
                chinese -> "。，、？！：；“”‘’".map(Char::toString) + listOf("……", "——")
                japanese -> listOf(state.period, state.comma) + "？！：；「」『』・ー〜".map(Char::toString)
                else -> ".,?!:;'\"…-–—~".map(Char::toString)
            }
            val values = when {
                full && c.numberSymbols -> "¥\$€£₩¢°‰±×÷≈≠≤≥∞√π^\u00a7¶©®™←→↑↓★☆✓✗•`".map(Char::toString)
                full -> punctuation + "()[]{}<>《》@#%&*+=/\\|_".map(Char::toString)
                else -> {
                    val marks = when {
                        japanese -> listOf(state.period, state.comma) + "？！'ー・".map(Char::toString)
                        chinese -> "。，、？！.'".map(Char::toString)
                        else -> ".,?!'-~".map(Char::toString)
                    }
                    val all = ("-/:~()…@“”".map(Char::toString) + marks +
                        "[]{}#%^*+=_\\|;<>¥\$€£「」『』&'\"`".map(Char::toString)).distinct()
                    if (c.numberSymbols) all.drop(18) else "1234567890".map(Char::toString) + all.take(18)
                }
            }.iterator()
            fun take(n: Int) = buildList { repeat(n) { if (values.hasNext()) add(pair(values.next()).w()) } }
            rows += if (full) listOf(tab) + take(13) else take(10) + back
            rows += if (full) listOf(symbols.w(1.75f)) + take(11) + enter.w(1.75f) else take(9) + enter.w(2f)
            rows += if (full) listOf(page.w(2.25f)) + take(10) + page.w(2.25f) else listOf(page.w()) + take(9) + page.w(1.5f)
        }
        phonetic -> {
            val tones = mapOf("ㄝ" to state.comma, "ㄡ" to state.period, "ㄥ" to question)
            val groups = c.layoutKeys.bopomofo.map { row -> row.map { label ->
                val alt = if (full) tones[label] else null
                KeySpec(label = label, accessibilityLabel = bopomofoLabel(label), hint = alt, pullDown = true,
                    onSwipeUp = alt?.let { { c.tabletSymbol(it) } }) {
                    if (alt != null && c.shifted) c.tabletSymbol(alt) else c.type(label)
                }.w()
            } }
            if (full) {
                rows += punctuation("`") + groups[0] + punctuation("=") + back
                rows += listOf(tab) + groups[1] + punctuation("[]\\")
                rows += listOf(language.w(1.75f)) + groups[2] + punctuation("'") + enter.w(1.75f)
                rows += listOf(shift.w(2.25f)) + groups[3] + shift.w(2.25f)
            } else {
                rows += groups[0] + back
                rows += groups[1] + enter.w(2f)
                rows += groups[2] + pair(state.comma, bang).w(1.5f)
                rows += groups[3] + pair(state.period, question).w()
            }
        }
        full -> {
            rows += listOf(tab) + keys("qwertyuiop") + punctuation("[]\\")
            rows += listOf(language.w(1.75f)) + keys("asdfghjkl") + punctuation(";'") + enter.w(1.75f)
            rows += listOf(shift.w(2.25f)) + keys("zxcvbnm") + punctuation(",./") + shift.w(2.25f)
        }
        else -> {
            rows += keys("qwertyuiop") + back
            val extra = phone.firstOrNull { it.label == "ー" || it.footnote != null && it.label == ";" }
            rows += keys("asdfghjkl") + listOfNotNull(extra?.w()) + enter.w(if (extra == null) 2f else 1.5f)
            rows += listOf(shift.w()) + keys("zxcvbnm") + listOf(pair(state.comma, bang).w(), pair(state.period, question).w(), shift.w(1.5f))
        }
    }
    val toggle = KeySpec(label = if (numeric) "ABC" else "123", utility = true, fontSize = 15f) {
        if (numeric) c.close() else c.open(Panel.Numbers)
    }
    val emoji = when {
        c.editorField.email -> pair("@", "_")
        c.editorField.address -> pair("/", ":")
        else -> KeySpec(icon = KeyIcon.Emoji, utility = true) { c.open(Panel.Emoji) }
    }
    val space = phone.first { it.sound == KeySound.Space }
    val hide = KeySpec(icon = KeyIcon.ChevronDown, utility = true) { c.hideKeyboard() }
    rows += if (full) listOf(toggle.w(1.4f), emoji.w(1.4f), space.w(7.5f), toggle.w(2.1f), hide.w(2.1f))
        else listOf(toggle.w(1.5f), emoji.w(), space.w(if (phonetic) 6.5f else 5.5f),
            (if (numeric) symbols else language).w(), toggle.w(1.5f), hide.w())

    val shortTop = full && !phonetic
    val step = 224f / (rows.size - if (shortTop) 0.25f else 0f)
    var y = 0f
    return buildList {
        rows.forEachIndexed { index, row ->
            val h = if (index == 0 && shortTop) step * 0.75f else step
            val indent = when {
                full || index == rows.lastIndex -> 0f
                phonetic -> index * 0.5f
                index == 1 && row.size == 10 -> 0.5f
                else -> 0f
            }
            val unit = 436f / (indent + row.sumOf { it.second.toDouble() }.toFloat())
            var x = 2f + indent * unit
            for ((spec, weight) in row) {
                add(Placed(x + 1.6f, y + 3.5f, weight * unit - 3.2f, h - 7f, spec))
                x += weight * unit
            }
            y += h
        }
    }
}
