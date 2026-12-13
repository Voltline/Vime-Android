package com.voltline.vime.keyboard

import com.voltline.vime.engine.ChineseLayout
import com.voltline.vime.engine.InputLanguage
import com.voltline.vime.ime.KeyboardLayout
import com.voltline.vime.ime.KeySound
import com.voltline.vime.ime.KeyboardController
import com.voltline.vime.ime.Panel

// The key planes of KeyboardView+Keys.swift and KeyboardView+PadLayout.swift,
// on iOS's 440-point basis: rows are `Metrics.rowStep` apart.

private const val ROW_STEP = 56f
private const val KEY_HEIGHT = 46.5f
private const val GAP = ROW_STEP - KEY_HEIGHT
private fun top(row: Int) = GAP / 2 + row * ROW_STEP

/** The 26-key plane. `search` types into the emoji search instead. */
fun qwertyPlane(c: KeyboardController, search: Boolean = false, tablet: Boolean = false, full: Boolean = false): List<Placed> {
    val state = c.state
    val japanese = c.language == InputLanguage.Japanese && !state.english
    val chinese = !search && state.language == "chinese"
    // What the layout prints on the letters (KeyboardView.letterKey).
    val korean = !search && c.koreanLetters
    val shuangpin = chinese && c.layout == ChineseLayout.Shuangpin
    val roots = if (chinese && c.layout.shapeCode) c.layoutKeys.roots else emptyMap()
    val keys = mutableListOf<Placed>()
    fun letter(ch: Char, x: Float, row: Int) {
        val value = ch.toString()
        val upper = c.shifted && !japanese
        val hint = when {
            search || full -> null
            tablet -> tabletLetterHint(c, ch)
            else -> c.swipes[value]
        }
        // Korean and the shape codes offer no accents or tones.
        val holds = if (search || korean || roots.isNotEmpty()) emptyList() else c.holds[value].orEmpty().map { if (upper) it.uppercase() else it }
        val jamo = if (korean) c.layoutKeys.korean[value]?.getOrNull(if (c.shifted) 1 else 0) else null
        val root = roots[value]
        keys += Placed(x, top(row), Metrics.LETTER_WIDTH, KEY_HEIGHT, KeySpec(
            label = jamo ?: root ?: if (upper || !state.english) value.uppercase() else value,
            hint = hint, pullDown = tablet, preview = !tablet, holds = holds, onHold = { c.literal(it) },
            onSwipeUp = hint?.let { { c.literal(it) } },
            footnote = if (shuangpin) c.layoutKeys.hints[value] else null,
            corner = if (root != null) value.uppercase() else null,
            letter = if (search) null else ch,
            accessibilityLabel = when { jamo != null -> jamo; root != null -> "$root，${value.uppercase()}"; else -> null },
            onTap = { if (search) c.emojiType(value) else c.letter(value) },
        ))
    }
    "qwertyuiop".forEachIndexed { i, ch -> letter(ch, Metrics.letterX(i), 0) }
    if (shuangpin && c.layoutKeys.semicolon) {
        // 微软 and 搜狗 双拼 type ing on ;, at the row's end as on a computer
        // keyboard; the row then lays out like the one with ー.
        "asdfghjkl".forEachIndexed { i, ch -> letter(ch, Metrics.letterX(i), 1) }
        keys += Placed(Metrics.letterX(9), top(1), Metrics.LETTER_WIDTH, KEY_HEIGHT, KeySpec(
            label = ";", preview = true, footnote = c.layoutKeys.hints[";"], accessibilityLabel = "分号", onTap = { c.type(";") }))
    } else if (c.prolongedRow && !search) {
        "asdfghjkl".forEachIndexed { i, ch -> letter(ch, Metrics.letterX(i), 1) }
        keys += Placed(Metrics.letterX(9), top(1), Metrics.LETTER_WIDTH, KEY_HEIGHT,
            KeySpec(label = "ー", preview = true, onTap = { c.type(state.prolonged ?: "ー") }))
    } else "asdfghjkl".forEachIndexed { i, ch -> letter(ch, 27.5f + i * 43.75f, 1) }
    keys += Placed(5f, top(2), 49.6f, KEY_HEIGHT, KeySpec(
        icon = when { c.capsLocked -> KeyIcon.CapsLock; c.shifted -> KeyIcon.ShiftOn; else -> KeyIcon.Shift },
        utility = true, onTap = { if (!search) c.shift() },
    ))
    "zxcvbnm".forEachIndexed { i, ch -> letter(ch, 70.7f + i * 43.8f, 2) }
    keys += if (search) Placed(385.4f, top(2), 49.6f, KEY_HEIGHT, KeySpec(
        icon = KeyIcon.Backspace, utility = true, repeats = true, sound = KeySound.Delete, onTap = { c.emojiBackspace() },
    )) else backspace(c, 385.4f, top(2), 49.6f, KEY_HEIGHT)
    val bottom = top(3)
    if (search) {
        keys += Placed(5f, bottom, 103.3f, KEY_HEIGHT, KeySpec(label = "返回", utility = true, fontSize = 16f) { c.open(Panel.Emoji) })
        keys += Placed(114.5f, bottom, 227.8f, KEY_HEIGHT, KeySpec(label = "", sound = KeySound.Space) { c.emojiType(" ") })
        keys += Placed(348.6f, bottom, 86.4f, KEY_HEIGHT, KeySpec(label = "完成", utility = true, fontSize = 16f) { c.open(Panel.Emoji) })
        return keys
    }
    keys += letterBottomRow(c, bottom, KEY_HEIGHT)
    return keys
}

/** KeyboardMetrics.bottomFrame on the 440-point phone basis. */
private fun letterBottomRow(c: KeyboardController, y: Float, h: Float): List<Placed> = buildList {
    val state = c.state
    val address = c.editorField.address
    val row = KeyboardLayout.forField(c.prefs.bottomRow, address)
    val gap = 6.6f
    val spaceWidth = 342.3f - 70.7f - (row.size - 1) * gap - 41.2f - (row.size - 2) * 36.8f
    var x = 70.7f
    fun pair(label: String, swipe: String) = KeySpec(label = label, hint = swipe, preview = true, fontSize = 15f,
        onSwipeUp = { c.literal(swipe) }, onTap = { c.literal(label) })
    add(Placed(5f, y, 59.8f, h, KeySpec(label = "123", utility = true, fontSize = 15f) { c.open(Panel.Numbers) }))
    for (key in row) {
        val item = when (key) {
            "language" -> languageKey(c, x, y, 41.2f, h)
            "space" -> Placed(x, y, spaceWidth, h, KeySpec(
                label = if (c.composing) state.spaceTitle.orEmpty() else c.languageFlash.orEmpty(),
                highlighted = !c.composing && c.languageFlash != null, fontSize = 15f,
                sound = KeySound.Space, onTap = { c.space() }))
            "emoji" -> Placed(x, y, 36.8f, h, when {
                c.editorField.email -> pair("@", "_")
                address -> pair("/", ":")
                else -> KeySpec(icon = KeyIcon.Emoji, utility = true) { c.open(Panel.Emoji) }
            })
            "punctuation" -> Placed(x, y, 36.8f, h, when {
                address -> pair(".", "-")
                state.english -> pair(".", ",")
                else -> pair(state.comma, state.period)
            })
            else -> {
                val symbol = key.substringAfter(':')
                Placed(x, y, 36.8f, h, KeySpec(label = symbol, preview = true, fontSize = 15f) { c.literal(symbol) })
            }
        }
        add(item)
        x += item.w + gap
    }
    add(returnKey(c, 348.6f, y, 86.4f, h))
}

/** 注音: the 大千 keyboard's four rows of symbols above the usual bottom
 *  row (KeyboardView+Bopomofo). The five rows share the height of the usual
 *  four: keys get shorter, gaps stay. Each symbol row lays out in eleven
 *  equal columns, a shorter row centred. */
fun bopomofoPlane(c: KeyboardController): List<Placed> {
    val keys = mutableListOf<Placed>()
    val height = (ROW_STEP * 3 + KEY_HEIGHT - GAP * 4) / 5
    fun rowTop(row: Int) = GAP / 2 + row * (height + GAP)
    val keyWidth = (430f - 10 * 5.5f) / 11
    val step = keyWidth + 5.5f
    val rows = c.layoutKeys.bopomofo
    rows.forEachIndexed { index, symbols ->
        val count = symbols.size + if (index == rows.size - 1) 1 else 0
        fun x(column: Int) = 5f + (11 - count) * step / 2 + column * step
        symbols.forEachIndexed { column, symbol ->
            keys += Placed(x(column), rowTop(index), keyWidth, height, KeySpec(
                label = symbol, fontSize = 19f, preview = true, accessibilityLabel = bopomofoLabel(symbol),
            ) { c.type(symbol) })
        }
        if (index == rows.size - 1) keys += backspace(c, x(symbols.size), rowTop(index), keyWidth, height)
    }
    keys += letterBottomRow(c, rowTop(rows.size), height)
    return keys
}

/** TalkBack reads a symbol as itself, a tone mark by its tone. */
internal fun bopomofoLabel(symbol: String) = when (symbol) {
    "ˊ" -> "二声"; "ˇ" -> "三声"; "ˋ" -> "四声"; "˙" -> "轻声"; else -> symbol
}

/** The 천지인 consonant keys' titles, and the punctuation the punctuation key
 *  cycles and flicks (KeyboardView+Cheonjiin). */
private val cheonjiinConsonants = listOf("ㄱㅋ", "ㄴㄹ", "ㄷㅌ", "ㅂㅍ", "ㅅㅎ", "ㅈㅊ", "ㅇㅁ")
private val cheonjiinPunctuation = listOf(".", ",", "?", "!", "~")

/** The Korean 천지인 pad, laid out as the kana pad: the vowel strokes
 *  ㅣ ㆍ ㅡ on top, the consonant keys below, utility keys either side. */
fun cheonjiinPlane(c: KeyboardController): List<Placed> {
    val keys = mutableListOf<Placed>()
    fun letter(title: String, stroke: String, column: Int, row: Int, label: String) {
        keys += Placed(gx[column], top(row), gw[1], KEY_HEIGHT,
            KeySpec(label = title, fontSize = 23f, preview = true, accessibilityLabel = label,
                letter = stroke.first(), pad = true) { c.cheonjiin(stroke) })
    }
    listOf("ㅣ" to "ㅣ（竖）", "ㆍ" to "ㆍ（点）", "ㅡ" to "ㅡ（横）").forEachIndexed { i, (stroke, label) -> letter(stroke, stroke, i + 1, 0, label) }
    cheonjiinConsonants.forEachIndexed { i, title ->
        val (column, row) = if (i < 6) (i % 3 + 1) to (i / 3 + 1) else 2 to 3
        letter(title, title.take(1), column, row, title)
    }
    keys += Placed(gx[0], top(0), gw[0], KEY_HEIGHT, KeySpec(icon = KeyIcon.ArrowRight, utility = true, accessibilityLabel = "下一个字") { c.cheonjiinNext() })
    keys += Placed(gx[0], top(1), gw[0], KEY_HEIGHT, KeySpec(icon = KeyIcon.Emoji, utility = true) { c.open(Panel.Emoji) })
    keys += languageKey(c, gx[0], top(2), gw[0], KEY_HEIGHT, label = "ABC", fontSize = 16f)
    keys += Placed(gx[0], top(3), gw[0], KEY_HEIGHT, KeySpec(label = "123", utility = true, fontSize = 16f) { c.open(Panel.Numbers) })
    // A tap cycles . , ? ! like a consonant key; a flick enters one mark at once.
    keys += Placed(gx[1], top(3), gw[1], KEY_HEIGHT, KeySpec(
        label = ".", fontSize = 23f, flicks = cheonjiinPunctuation, accessibilityLabel = "标点", letter = '.', pad = true,
        onFlick = { if (it == 0) c.cheonjiinPunctuation() else c.literal(cheonjiinPunctuation[it]) }))
    keys += Placed(gx[3], top(3), gw[3], KEY_HEIGHT, KeySpec(label = "符号", utility = true, fontSize = 16f) { c.open(Panel.Symbols) })
    keys += backspace(c, gx[4], top(0), gw[4], KEY_HEIGHT)
    keys += Placed(gx[4], top(1), gw[4], KEY_HEIGHT, KeySpec(
        label = if (c.composing) c.state.spaceTitle ?: "空格" else "空格", utility = true, fontSize = 16f, sound = KeySound.Space) { c.space() })
    keys += returnKey(c, gx[4], top(2), gw[4], ROW_STEP + KEY_HEIGHT, fontSize = 16f)
    return keys
}

/** 中/A: English and back. A swipe up switches to the other language on
 *  (KeyboardView.configureQuickSwitch); with three on, up-left and up-right
 *  pick one each. */
internal fun languageKey(c: KeyboardController, x: Float, y: Float, w: Float, h: Float, label: String? = null, fontSize: Float = 15f): Placed {
    val targets = c.quickSwitchLanguages
    val two = targets.size >= 2
    return Placed(x, y, w, h, KeySpec(
        label = label ?: "", toggle = if (label == null) c.language.glyph to c.state.english else null,
        hint = when { two -> "${targets[0].glyph}·${targets[1].glyph}"; targets.isNotEmpty() -> targets[0].glyph; else -> null },
        utility = true, fontSize = fontSize, guardedTap = true,
        onSwipeUp = if (targets.isNotEmpty()) ({ c.switchLanguage() }) else null,
        swipeOptions = if (two) targets.take(2).map { it.glyph } else null,
        onSwipeOption = if (two) ({ c.switchLanguage(it) }) else null,
        onTap = { c.toggleEnglish() },
    ))
}

internal fun returnKey(c: KeyboardController, x: Float, y: Float, w: Float, h: Float, fontSize: Float = 15f): Placed {
    val action = c.returnAction
    val label = if (c.composing) c.state.enterTitle ?: "确认" else action ?: "换行"
    return Placed(x, y, w, h, KeySpec(
        label = label, utility = true, accent = !c.composing && action != null, fontSize = fontSize,
        sound = KeySound.Return, onTap = { c.enter() },
        onLongPress = if (!c.composing && c.sendsOnReturn) ({ c.insertLineBreak() }) else null,
    ))
}

/** ⌫: repeats while held; one swipe clears the line (or what is being typed)
 *  and the other deletes character by character, left and up by 删除键滑动. */
internal fun backspace(c: KeyboardController, x: Float, y: Float, w: Float, h: Float) = Placed(x, y, w, h,
    KeySpec(icon = KeyIcon.Backspace, utility = true, repeats = true, sound = KeySound.Delete,
        hint = null, onSwipeUp = { c.deleteLine() }, onWordRepeat = { c.deleteWordBackward() },
        onDeleteStepsBegin = { c.deleteStepsBegin() }, onDeleteStep = { c.deleteStep(it) }) { c.backspace() })

private val gx = Metrics.gridX
private val gw = Metrics.gridW
private val nx = Metrics.numberX
private val nw = Metrics.numberW

/** The rail's height: three grid rows. */
const val RAIL_HEIGHT = 2 * ROW_STEP + KEY_HEIGHT
val railTop = top(0)
/** Where the rails sit, for the touch cells of the keys around them. */
val nineKeyRailBox = listOf(Placed(gx[0], railTop, gw[0], RAIL_HEIGHT, KeySpec()))
val numberRailBox = listOf(Placed(nx[0], railTop, nw[0], RAIL_HEIGHT, KeySpec()))

/** Chinese nine-key. The left rail is drawn separately ([NineKeyRail]). */
fun nineKeyPlane(c: KeyboardController): List<Placed> {
    val keys = mutableListOf<Placed>()
    val composing = c.composing
    val letters = listOf("", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ")
    for (index in 0 until 9) {
        val row = index / 3
        val column = index % 3 + 1
        val spec = if (index == 0) {
            // KeyboardView+NineKey: only the centre changes while composing.
            val marks = listOf("，", "。", "？", "！", "…")
            fun enter(direction: Int) {
                if (direction == 0 && c.composing) c.type("'") else c.literal(marks[direction])
            }
            KeySpec(label = if (composing) "分词" else "，。?!", fontSize = 20f,
                accessibilityLabel = if (composing) "分词" else "标点",
                flicks = marks, flickHints = false, previewFlickCenter = !composing, onFlick = ::enter,
                letter = '1', pad = true) { enter(0) }
        } else KeySpec(label = letters[index], fontSize = 20f, letter = '1' + index, pad = true) { c.type((index + 1).toString()) }
        keys += Placed(gx[column], top(row), gw[column], KEY_HEIGHT, spec)
    }
    keys += backspace(c, gx[4], top(0), gw[4], KEY_HEIGHT)
    keys += Placed(gx[4], top(1), gw[4], KEY_HEIGHT, KeySpec(label = "重输", utility = true, fontSize = 16f) { c.clearComposition() })
    keys += Placed(gx[4], top(2), gw[4], KEY_HEIGHT, KeySpec(icon = KeyIcon.Emoji, utility = true) { c.open(Panel.Emoji) })
    keys += Placed(gx[0], top(3), gw[0], KEY_HEIGHT, KeySpec(label = "123", utility = true, fontSize = 14f) { c.open(Panel.Numbers) })
    keys += Placed(gx[1], top(3), gw[1], KEY_HEIGHT, KeySpec(label = "符号", utility = true, fontSize = 14f) { c.open(Panel.Symbols) })
    keys += Placed(gx[2], top(3), gw[2], KEY_HEIGHT, KeySpec(
        label = if (composing) c.state.spaceTitle ?: "空格" else "空格", utility = true, fontSize = 14f, sound = KeySound.Space) { c.space() })
    keys += languageKey(c, gx[3], top(3), gw[3], KEY_HEIGHT, fontSize = 14f)
    keys += returnKey(c, gx[4], top(3), gw[4], KEY_HEIGHT, fontSize = 14f)
    return keys
}

/** Labels of KeyboardKanaLayout.keys: centre, left, up, right, down. */
private val kanaFlicks = listOf("あいうえお", "かきくけこ", "さしすせそ", "たちつてと", "なにぬねの", "はひふへほ",
    "まみむめも", "や「ゆ」よ", "らりるれろ", "わをんー〜").map { word -> word.map(Char::toString) }

/** Japanese kana flick pad. */
fun kanaPlane(c: KeyboardController): List<Placed> {
    val keys = mutableListOf<Placed>()
    keys += Placed(gx[0], top(0), gw[0], KEY_HEIGHT, KeySpec(icon = KeyIcon.ArrowRight, utility = true) { c.kanaAdvance() })
    keys += Placed(gx[0], top(1), gw[0], KEY_HEIGHT, KeySpec(icon = KeyIcon.Undo, utility = true) { c.kanaUndo() })
    keys += languageKey(c, gx[0], top(2), gw[0], KEY_HEIGHT, label = "ABC", fontSize = 16f)
    keys += Placed(gx[0], top(3), gw[0], KEY_HEIGHT, KeySpec(label = "123", utility = true, fontSize = 16f) { c.open(Panel.Numbers) })
    for (index in 0 until 9) {
        val flicks = kanaFlicks[index]
        keys += Placed(gx[index % 3 + 1], top(index / 3), gw[1], KEY_HEIGHT,
            KeySpec(label = flicks[0], fontSize = 23f, flicks = flicks, onFlick = { c.kana(index, it) },
                letter = flicks[0].first(), pad = true))
    }
    keys += Placed(gx[1], top(3), gw[1], KEY_HEIGHT, KeySpec(label = "゛゜小", fontSize = 16f, letter = '゛', pad = true) { c.kanaModifier() })
    keys += Placed(gx[2], top(3), gw[2], KEY_HEIGHT,
        KeySpec(label = "わ", fontSize = 23f, flicks = kanaFlicks[9], onFlick = { c.kana(9, it) }, letter = 'わ', pad = true))
    keys += Placed(gx[3], top(3), gw[3], KEY_HEIGHT, KeySpec(
        label = "、。?!", fontSize = 16f, flicks = listOf("、", "。", "？", "！", "…"), flickHints = false, onFlick = { c.kanaPunctuation(it) },
        letter = '、', pad = true))
    keys += backspace(c, gx[4], top(0), gw[4], KEY_HEIGHT)
    keys += Placed(gx[4], top(1), gw[4], KEY_HEIGHT, KeySpec(
        label = if (c.composing) c.state.spaceTitle ?: "空格" else "空格", utility = true, fontSize = 16f, sound = KeySound.Space) { c.space() })
    keys += returnKey(c, gx[4], top(2), gw[4], ROW_STEP + KEY_HEIGHT, fontSize = 16f)
    return keys
}

/** The number pad, on its own columns (KeyboardMetrics.numberPadFrame,
 *  equalColumns). Its left rail holds the symbols. */
fun numberPlane(c: KeyboardController): List<Placed> {
    val keys = mutableListOf<Placed>()
    val variants = c.catalogs?.symbolVariants.orEmpty()
    fun symbol(value: String, x: Float, y: Float, w: Float, h: Float, size: Float = 20f, utility: Boolean = false) =
        Placed(x, y, w, h, KeySpec(label = value, fontSize = size, utility = utility, holds = variants[value].orEmpty().let { if (it.isEmpty()) it else listOf(value) + it },
            onHold = { c.literal(it) }) { c.numberKey(value) })
    // The operators are drawn as one rail ([OperatorRail]).
    for (digit in 1..9) {
        val index = digit - 1
        keys += symbol(digit.toString(), nx[index % 3 + 1], top(index / 3), nw[1], KEY_HEIGHT)
    }
    keys += backspace(c, nx[4], top(0), nw[4], KEY_HEIGHT)
    keys += Placed(nx[4], top(1), nw[4], KEY_HEIGHT, KeySpec(label = "空格", utility = true, fontSize = 16f, sound = KeySound.Space) { c.space() })
    if (c.editorField.phone) keys += symbol("+", nx[4], top(2), nw[4], KEY_HEIGHT, utility = true)
    else keys += Placed(nx[4], top(2), nw[4], KEY_HEIGHT, KeySpec(icon = KeyIcon.Emoji, utility = true) { c.open(Panel.Emoji) })
    keys += Placed(nx[0], top(3), nw[0], KEY_HEIGHT, KeySpec(label = "ABC", accent = true, fontSize = 16f, medium = true) { c.close() })
    if (c.editorField.phone) keys += symbol("*", nx[1], top(3), nw[1], KEY_HEIGHT, utility = true)
    else keys += Placed(nx[1], top(3), nw[1], KEY_HEIGHT, KeySpec(label = "符号", utility = true, fontSize = 14f) { c.open(Panel.Symbols) })
    keys += symbol("0", nx[2], top(3), nw[2], KEY_HEIGHT)
    keys += symbol(if (c.editorField.phone) "#" else ".", nx[3], top(3), nw[3], KEY_HEIGHT, size = 14f, utility = true)
    keys += returnKey(c, nx[4], top(3), nw[4], KEY_HEIGHT, fontSize = 14f)
    return keys
}

/** 数字布局 = 全键盘: iOS's number and symbol pages like the system's
 *  Chinese keyboard (KeyboardView.rebuildKeys). Digits and symbols on two
 *  rows of ten, seven punctuation keys between #+= and ⌫, then ABC, emoji,
 *  a wide space, the punctuation key and return. */
fun fullNumberPlane(c: KeyboardController): List<Placed> {
    val keys = mutableListOf<Placed>()
    val variants = c.catalogs?.symbolVariants.orEmpty()
    val state = c.state
    val punctuation = when (c.state.language) {
        "chinese" -> listOf("。", "，", "、", "？", "！", ".", "'")
        "japanese" -> listOf(state.period, state.comma, "？", "！", "'", "ー", "・")
        else -> listOf(".", ",", "?", "!", "'", "-", "~")
    }
    val rows = if (!c.numberSymbols) listOf(
        "1234567890".map { it.toString() }, listOf("-", "/", ":", "~", "(", ")", "…", "@", "“", "”"), punctuation,
    ) else listOf(
        listOf("[", "]", "{", "}", "#", "%", "^", "*", "+", "="), listOf("_", "\\", "|", ";", "<", ">", "¥", "$", "€", "£"),
        listOf("「", "」", "『", "』", "&", "'", "\""),
    )
    fun symbol(value: String, x: Float, y: Float, w: Float) = Placed(x, y, w, KEY_HEIGHT, KeySpec(
        label = value, fontSize = 21f, preview = true,
        holds = variants[value].orEmpty().let { if (it.isEmpty()) it else listOf(value) + it }, onHold = { c.literal(it) },
    ) { c.numberKey(value) })
    for (row in 0..1) rows[row].forEachIndexed { i, value -> keys += symbol(value, 5f + i * 43.8f, top(row), 36.8f) }
    val third = listOf(70.7f, 114.5f, 158.3f, 202.1f, 245.9f, 289.7f, 333.5f)
    rows[2].forEachIndexed { i, value -> keys += symbol(value, third[i], top(2), 36.8f) }
    keys += Placed(5f, top(2), 49.6f, KEY_HEIGHT, KeySpec(label = if (c.numberSymbols) "123" else "#+=", utility = true, fontSize = 21f) {
        c.toggleNumberSymbols()
    })
    keys += backspace(c, 385.4f, top(2), 49.6f, KEY_HEIGHT)
    val bottom = top(3)
    keys += Placed(5f, bottom, 59.8f, KEY_HEIGHT, KeySpec(label = if (c.usesKana) "かな" else "ABC", utility = true, fontSize = 16f, medium = true) { c.close() })
    keys += Placed(70.7f, bottom, 36.8f, KEY_HEIGHT, KeySpec(icon = KeyIcon.Emoji, utility = true) { c.open(Panel.Emoji) })
    keys += Placed(114.5f, bottom, 301.1f - 6.3f - 114.5f, KEY_HEIGHT, KeySpec(
        label = if (c.composing) state.spaceTitle.orEmpty() else "", fontSize = 15f, sound = KeySound.Space, onTap = { c.space() },
    ))
    keys += Placed(301.1f, bottom, 41.2f, KEY_HEIGHT, KeySpec(
        label = state.comma, hint = state.period, preview = true, fontSize = 15f,
        onSwipeUp = { c.type(state.period) }, onTap = { c.type(state.comma) },
    ))
    keys += returnKey(c, 348.6f, bottom, 86.4f, KEY_HEIGHT)
    return keys
}

val numberRailSymbols = listOf("+", "-", "×", "/", "%", "¥", "(", ")", "=", ":", "@", "#")

/** Common punctuation above the number pad. */
