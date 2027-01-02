package com.voltline.vime.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import com.voltline.vime.app.LocalAppLocale
import com.voltline.vime.app.tr
import com.voltline.vime.app.trFmt
import com.voltline.vime.app.translate
import com.voltline.vime.app.translateFmt
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.LaunchedEffect
import com.voltline.vime.ime.KeySound
import com.voltline.vime.ime.KeyboardPrefs
import kotlin.math.abs
import kotlin.math.roundToInt

/** What a key shows and does. Coordinates are on iOS's 440-point basis. */
class KeySpec(
    val label: String = "",
    val icon: KeyIcon? = null,
    /** The small symbol in the corner a swipe up types. */
    val hint: String? = null,
    val utility: Boolean = false,
    /** Filled with the theme's accent (a return key with an action). */
    val accent: Boolean = false,
    /** Text in the accent colour (the first nine-key syllable). */
    val highlighted: Boolean = false,
    /** Label size in points on the 440 basis. */
    val fontSize: Float = 21f,
    /** Medium weight, as the ABC keys back to the letters (KeyboardView.backKeyFont). */
    val medium: Boolean = false,
    /** The bubble above the key while pressed, as letter keys show. */
    val preview: Boolean = false,
    val sound: KeySound = KeySound.Standard,
    /** Repeats while held, as ⌫ does. */
    val repeats: Boolean = false,
    /** What a long press offers; the first is preselected. */
    val holds: List<String> = emptyList(),
    val onHold: ((String) -> Unit)? = null,
    val onSwipeUp: (() -> Unit)? = null,
    val pullDown: Boolean = false,
    /** Two swipe-up targets, up-left and up-right (the language key with
     *  three languages on); a swipe up then calls `onSwipeOption`. */
    val swipeOptions: List<String>? = null,
    val onSwipeOption: ((Int) -> Unit)? = null,
    /** Small text along the bottom edge: a 双拼 key's initial and finals. */
    val footnote: String? = null,
    /** The Latin letter in the bottom-right corner of a 仓颉/五笔 key. */
    val corner: String? = null,
    /** Kana flicks: centre, left, up, right, down. */
    val flicks: List<String>? = null,
    val onFlick: ((Int) -> Unit)? = null,
    /** Whether the four flick targets show around the label. */
    val flickHints: Boolean = true,
    val previewFlickCenter: Boolean = false,
    /** The 中/A capsule: the language glyph, and whether English is on. */
    val toggle: Pair<String, Boolean>? = null,
    /** Held 0.45 s: the Send key's line break. */
    val onLongPress: (() -> Unit)? = null,
    /** A repeat held past 1.2 s takes words instead (⌫). */
    val onWordRepeat: (() -> Unit)? = null,
    /** ⌫'s stepwise swipe: begun, then steps (below zero deletes that many
     *  characters, above zero gives them back). */
    val onDeleteStepsBegin: (() -> Unit)? = null,
    val onDeleteStep: ((Int) -> Unit)? = null,
    /** Corner radius in points; the edit panel's keys are rounder. */
    val radius: Float? = null,
    /** An icon with a title: stacked on a narrow key, side by side on a wide one. */
    val stacked: Boolean = false,
    /** Shown greyed (复制 and 剪切 with nothing selected); its action does nothing. */
    val dimmed: Boolean = false,
    /** A letter key's letter, for hit correction and touch calibration. */
    val letter: Char? = null,
    /** A key of the nine-key, kana or 천지인 pad: `letter` (a digit, kana or
     *  stroke) is for touch calibration only, the key looks and acts as before. */
    val pad: Boolean = false,
    /** Applies LanguageSwitchGuard accidental-tap suppression on tap (not swipe up). */
    val guardedTap: Boolean = false,
    /** TalkBack accessibility label; falls back to label or icon description. */
    val accessibilityLabel: String? = null,
    val onTap: () -> Unit = {},
)

/** Where a letter tap went after calibration and hit correction (EngineHost+HitCorrection). */
class LetterHit(val letter: Char, val raw: Char, val calibrated: Boolean, val corrected: Boolean, val body: Rect)

/** A letter key on screen, for the neighbours a tap may move to. */
class LetterSlot(var rect: Rect, var spec: KeySpec)

/** A key at x, y with a width and height, in 440-basis units. */
class Placed(val x: Float, val y: Float, val w: Float, val h: Float, val spec: KeySpec)

/** The bubble or options strip drawn over the keyboard for the key held. */
@Stable
class KeyOverlay {
    var rect by mutableStateOf(Rect.Zero); private set
    var text by mutableStateOf<String?>(null); private set
    /** A swipe-up symbol or flick kana rather than the key's own letter. */
    var alternate by mutableStateOf(false); private set
    var options by mutableStateOf<List<String>>(emptyList()); private set
    var selected by mutableIntStateOf(0)
    var rootWidth = 0f
    private var clearJob: Job? = null

    fun bubble(at: Rect, value: String, alternate: Boolean = false) {
        clearJob?.cancel(); clearJob = null
        rect = at; text = value; this.alternate = alternate; options = emptyList()
    }
    fun offer(at: Rect, values: List<String>) {
        clearJob?.cancel(); clearJob = null
        rect = at; options = values; text = null; selected = 0
    }
    /** ⌫'s track while swiping, up or left (KeyboardDeletePrompt): clearing,
     *  armed once a release would clear; or stepping through characters. */
    var deleteKey by mutableStateOf<Rect?>(null); private set
    var deleteArmed by mutableStateOf(false)
    var deleteLeftward by mutableStateOf(false); private set
    var deleteSteps by mutableStateOf(false); private set
    /** Stepping leftward: how far the track reaches past the key, following the finger. */
    var deleteReach by mutableStateOf(0f)
    fun pullDelete(at: Rect, leftward: Boolean = false, steps: Boolean = false) {
        clearJob?.cancel(); clearJob = null
        deleteKey = at; deleteArmed = false; deleteLeftward = leftward; deleteSteps = steps; deleteReach = 0f
        text = null; options = emptyList()
    }
    /** 删除键滑动: up steps and left clears when true; left steps and up clears otherwise. */
    var deleteSwipeSwapped: () -> Boolean = { false }
    /** What the stepwise swipe has taken so far, for its caption. */
    var deleteStepsTaken: () -> String = { "" }

    fun clear() {
        clearJob?.cancel(); clearJob = null
        text = null; options = emptyList(); deleteKey = null; deleteArmed = false
    }

    fun clearAfter(scope: kotlinx.coroutines.CoroutineScope, dwellMs: Int) {
        if (dwellMs <= 0 || text == null || options.isNotEmpty() || deleteKey != null) {
            clear()
            return
        }
        clearJob?.cancel()
        // The scope is the key's: when the tap swaps the plane (a language
        // swipe), the key leaves and cancels the wait, and the bubble still
        // goes. A newer bubble clears clearJob first, so it stays.
        var job: Job? = null
        job = scope.launch {
            try { delay(dwellMs.toLong()) } finally { if (clearJob === job) clear() }
        }
        clearJob = job
    }

    /** Caret steps from the space bar held, or a sideways swipe on a key. */
    var onCursor: (Int, Int) -> Unit = { _, _ -> }
    /** Sideways swipes move the caret only while nothing is being composed. */
    var allowsSwipeCursor: () -> Boolean = { true }
    /** 按键预览 in the app: letter bubbles while pressed. */
    var previews = true
    /** 按键预览停留时间 (ms) after key release. */

    /** The letter keys showing, in root pixels. */
    val letters = HashMap<Char, LetterSlot>()
    /** Resolves a letter touch: the touched letter, the point, the time since the last letter went down. */
    var resolveLetter: (Char, Offset, Long?) -> LetterHit? = { _, _, _ -> null }
    var onLetterTap: (LetterHit, Offset) -> Unit = { _, _ -> }
    var lastLetterDown: Long? = null
    /** Count of currently held keys for rolling-overlap detection (LanguageSwitchGuard). */
    // Keep each pointer separate, even if two fingers resolve to the same key.
    // LinkedHashMap iteration follows press order, independently of lift order.
    private val held = linkedMapOf<androidx.compose.ui.input.pointer.PointerId, Char>()
    val heldLetters: String get() = held.values.joinToString("")
    fun pressLetter(id: androidx.compose.ui.input.pointer.PointerId, letter: Char) { held[id] = letter }
    fun releaseLetter(id: androidx.compose.ui.input.pointer.PointerId) {
        if (held.remove(id) == null || !previews || options.isNotEmpty() || deleteKey != null) return
        val latest = held.values.lastOrNull()?.let { letters[it] } ?: return
        if (latest.spec.preview) bubble(latest.rect, latest.spec.label)
    }
    var activePointers = 0

    /** A letter key pressed through another key's area (the emoji key's top):
     *  it shows pressed while that key's own body does not. */
    var borrowedPress by mutableStateOf<Char?>(null)

    /** KeyboardTouchSurface.letterAboveEmojiKey: the emoji key sits under Z
     *  and X, and a first letter often lands low. A touch above the top 45%
     *  of its body (the gap above included) presses the letter key right
     *  above that is nearest the finger; the rest opens emoji. [body] and
     *  [point] are in root pixels. */
    fun letterAboveEmojiKey(body: Rect, point: Offset): LetterSlot? {
        if (point.y >= body.top + body.height * EMOJI_KEY_LETTER_SHARE) return null
        // Letter keys only: the nine-key, kana and 천지인 pads keep their emoji key whole.
        val above = letters.values.filter { !it.spec.pad && it.rect.bottom <= body.top + 1 && body.top - it.rect.bottom < body.height }
        val rowBottom = above.maxOfOrNull { it.rect.bottom } ?: return null
        return above.filter { abs(it.rect.bottom - rowBottom) < 1 }.minByOrNull { abs(it.rect.center.x - point.x) }
    }

    companion object {
        /** How much of the emoji key, from its top, types the letter above. */
        const val EMOJI_KEY_LETTER_SHARE = 0.45f
    }

    /** Glide typing (KeyboardTouchSurface's glide gesture): whether a lone
     *  letter press may become a glide, and the path, in root pixels, when
     *  the finger lifts. */
    var allowsGlide: () -> Boolean = { false }
    var onGlideEnd: (List<Offset>) -> Unit = {}
    /** The glide trail: points the finger passed, with when (uptime ms). */
    val trail = androidx.compose.runtime.mutableStateListOf<Pair<Offset, Long>>()
    fun glidePoint(point: Offset) { trail.add(point to android.os.SystemClock.uptimeMillis()) }

    /** KeyboardTouchSurface.startsGlide: a letter press becomes a glide once
     *  the finger is on another letter key. A move straight up stays the
     *  key's swipe-up symbol, though it may reach the key above; a glide to
     *  that key leans sideways, as each row is offset by half a key. */
    fun startsGlide(body: Rect, origin: Offset, point: Offset, own: Char?, touched: Char?, unit: Float): Boolean {
        if (body.isEmpty || body.inflate(2 * unit).contains(point)) return false
        val target = letters.entries.firstOrNull { it.value.rect.contains(point) }?.key ?: return false
        if (target == own || target == touched) return false
        val dx = point.x - origin.x
        val dy = point.y - origin.y
        return !(dy < 0 && abs(dx) < body.width * 0.35f)
    }

    /** KeyHoldOptionsPopup's geometry, `pt` being one 440-basis point in pixels. */
    fun holdCell(pt: Float) = rect.width.coerceIn(30 * pt, 44 * pt)
    fun holdPadding(pt: Float) = 4 * pt
    /** The left edge of the first option cell: centred over the key, the row kept on screen. */
    fun optionsLeft(pt: Float): Float {
        val cell = holdCell(pt)
        val padding = holdPadding(pt)
        val width = cell * options.size + padding * 2
        val left = (rect.center.x - padding - cell / 2).coerceIn(2f, (rootWidth - width - 2f).coerceAtLeast(2f))
        return left + padding
    }
    fun optionIndex(x: Float, pt: Float): Int =
        ((x - optionsLeft(pt)) / holdCell(pt)).toInt().coerceIn(0, (options.size - 1).coerceAtLeast(0))
}

/** Draws a plane of placed keys. */
@Composable
fun Plane(
    keys: List<Placed>, metrics: Metrics, colors: Palette, overlay: KeyOverlay, feedback: (KeySound) -> Unit,
    reserved: List<Placed> = emptyList(),
    extra: @Composable BoxScope.() -> Unit = {},
) {
    Box(Modifier.size(metrics.width, metrics.planeHeight)) {
        // KeyboardTouchSurface: the whole plane is split among the keys, so a
        // touch anywhere on it reaches the key whose cell holds it.
        val width = metrics.width.value / metrics.scale
        val aprons = remember(keys, reserved, width) {
            touchCells(keys, width, Metrics.PLANE_HEIGHT, reserved).mapValues { (k, cell) ->
                Apron(k.x - cell.left, k.y - cell.top, cell.right - (k.x + k.w), cell.bottom - (k.y + k.h))
            }
        }
        for (key in keys) Key(key, metrics, colors, overlay, feedback, aprons[key] ?: Apron.None)
        extra()
    }
}

/** The band around a key's painted body that still takes its touches
 *  (its [TouchCell] less the body), in points of the 440 basis. */
class Apron(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    companion object { val None = Apron(0f, 0f, 0f, 0f) }
}

@Composable
fun BoxScope.Key(placed: Placed, metrics: Metrics, colors: Palette, overlay: KeyOverlay, feedback: (KeySound) -> Unit,
                 apronPt: Apron = Apron.None) {
    val spec by rememberUpdatedState(placed.spec)
    val letterKey = placed.spec.letter
    DisposableEffect(letterKey, overlay) {
        onDispose { if (letterKey != null) overlay.letters.remove(letterKey) }
    }
    var pressed by remember { mutableStateOf(false) }
    var flick by remember { mutableIntStateOf(0) }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val radius = with(density) { metrics.h(spec.radius ?: metrics.keyRadius).toPx() }
    val shadow = with(density) { 0.8.dp.toPx() }
    val locale = LocalAppLocale.current
    val description = remember(locale, spec.accessibilityLabel, spec.label, spec.icon, spec.toggle, spec.sound) {
        spec.accessibilityLabel
            ?: spec.label.takeIf { it.isNotEmpty() }
            ?: spec.toggle?.let { (own, en) -> translateFmt("切换至 %s", locale, if (en) own else "English") }
            ?: "空格".takeIf { spec.sound == KeySound.Space }
            ?: when (spec.icon) {
                KeyIcon.Shift, KeyIcon.ShiftOn, KeyIcon.CapsLock -> "切换大小写"
                KeyIcon.Backspace -> "退格"
                KeyIcon.Emoji -> "表情"
                KeyIcon.ChevronDown -> "收起键盘"
                KeyIcon.ChevronUp -> "收起面板"
                KeyIcon.Close -> "关闭"
                KeyIcon.Undo -> "撤销"
                KeyIcon.Return -> "回车"
                KeyIcon.Search -> "搜索"
                KeyIcon.Clipboard -> "剪贴板"
                KeyIcon.Sliders -> "快捷设置"
                KeyIcon.LineStart -> "行首"
                KeyIcon.LineEnd -> "行尾"
                KeyIcon.WordLeft -> "前一词"
                KeyIcon.WordRight -> "后一词"
                KeyIcon.Paste -> "粘贴"
                KeyIcon.ArrowLeft, KeyIcon.Left -> "左移光标"
                KeyIcon.ArrowRight, KeyIcon.Right -> "右移光标"
                KeyIcon.ArrowUp, KeyIcon.Up -> "上移光标"
                KeyIcon.ArrowDown, KeyIcon.Down -> "下移光标"
                KeyIcon.Eraser -> "清空"
                KeyIcon.Globe -> "切换语言"
                KeyIcon.Keyboard -> "返回键盘"
                else -> null
            }
    }
    // KeyboardKey.updateAppearance: any held key takes the pressed fill.
    val art = LocalSkinArt.current
    val imageRole = when {
        spec.letter != null && !spec.pad -> "letter." + spec.letter
        spec.sound == KeySound.Return -> "return"
        spec.sound == KeySound.Space -> "space"
        spec.repeats -> "backspace"
        spec.toggle != null || spec.guardedTap -> "language"
        spec.icon == KeyIcon.Emoji -> "emoji"
        spec.icon in listOf(KeyIcon.Shift, KeyIcon.ShiftOn, KeyIcon.CapsLock) -> "shift"
        spec.label in listOf("123", "ABC", "#+=", "かな") -> "numbers"
        spec.label in listOf("，", ",", "、") -> "comma"
        else -> spec.label
    }
    val image = art?.image(imageRole)
    val background = when {
        pressed || (letterKey != null && overlay.borrowedPress == letterKey) -> colors.pressed
        spec.accent -> colors.accent
        spec.utility -> colors.utility
        else -> colors.key
    }
    // The touch area is the key's cell; the painted body (bounds) and its
    // accessibility node stay the key's own rect.
    val apron = with(density) { Offset(metrics.h(apronPt.left).toPx(), metrics.v(apronPt.top).toPx()) }
    Box(
        Modifier
            .offset(metrics.h(placed.x - apronPt.left), metrics.v(placed.y - apronPt.top))
            .size(metrics.h(placed.w + apronPt.left + apronPt.right), metrics.v(placed.h + apronPt.top + apronPt.bottom))
            .pointerInput(metrics.scale, overlay, apron) {
                val threshold = 22.dp.toPx()
                // iOS's gesture distances are in points of the 440 basis.
                val unit = metrics.h(1f).toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val downAt0 = down.position - apron
                    // The emoji key's top types the letter above, as that key.
                    val borrowed = if (spec.icon == KeyIcon.Emoji) overlay.letterAboveEmojiKey(bounds, bounds.topLeft + downAt0) else null
                    val touched = borrowed?.spec ?: spec
                    val downAt = down.uptimeMillis
                    val hadOtherHeldKey = overlay.activePointers > 0
                    overlay.activePointers += 1
                    try {
                        val priorLetterDown = overlay.lastLetterDown
                        val point = bounds.topLeft + downAt0
                        // iOS's KeyboardTouchSurface.beginPress: the calibrated, corrected letter.
                        val hit = touched.letter?.let { letter ->
                            val iki = priorLetterDown?.let { downAt - it }?.takeIf { it in 1..1000 }
                            overlay.lastLetterDown = downAt
                            overlay.resolveLetter(letter, point, iki)
                        }
                        if (touched.letter == null && !touched.guardedTap) overlay.lastLetterDown = null
                        val allowGuardedTap = if (touched.guardedTap) {
                            val w = bounds.width.coerceAtLeast(1f)
                            val h = bounds.height.coerceAtLeast(1f)
                            val dx = ((downAt0.x - w / 2f) / w).toDouble()
                            val dy = ((downAt0.y - h / 2f) / h).toDouble()
                            val ikiSec = priorLetterDown?.let { (downAt - it) / 1000.0 }?.takeIf { it >= 0.0 }
                            LanguageSwitchGuard.shouldAllow(
                                LanguageSwitchGuard.TapContext(
                                    dx = dx,
                                    dy = dy,
                                    ikiSinceLastLetterSec = ikiSec,
                                    hasOtherHeldKey = hadOtherHeldKey,
                                    isComposing = !overlay.allowsSwipeCursor(),
                                )
                            )
                        } else true
                        val slot = hit?.let { overlay.letters[it.letter] }
                        val current = slot?.spec ?: touched
                        current.letter?.let { overlay.pressLetter(down.id, it) }
                        val keyRect = slot?.rect ?: bounds
                        // A lone letter press keeps its path while it may become a glide.
                        var glidePath: MutableList<Offset>? =
                            if (!hadOtherHeldKey && touched.letter.let { it != null && it.isLetter() && it.code < 128 } && overlay.allowsGlide()) mutableListOf(point) else null
                        var gliding = false
                        var lifted = false
                        if (borrowed != null) overlay.borrowedPress = current.letter ?: touched.letter else pressed = true
                        if (!touched.guardedTap || allowGuardedTap) feedback(current.sound)
                        if ((current.preview && overlay.previews)) overlay.bubble(keyRect, current.label)
                        val start = down.position
                        // KeyboardKey: repeats after 0.42 s every 65 ms; from 1.2 s, words every 110 ms.
                        var nextRepeat = downAt + 420
                        val wordsFrom = downAt + 420 + 780
                        val holdAt = downAt + 450
                        val spaceAt = downAt + 350
                        val isSpace = current.sound == com.voltline.vime.ime.KeySound.Space
                        var repeated = false
                        var offering = false
                        var held = false
                        var swiped = false
                        var swipeSide = 0
                        var moved = false
                        // ⌫ swiped: clearing the line (pulling) or stepping
                        // through characters, one up and the other left.
                        var pulling = false
                        var pullLeftward = false
                        var stepping = false
                        var stepAnchor = start
                        // The caret follows the finger: space held, or a sideways swipe.
                        var cursor = false
                        var anchor = start
                        flick = 0
                        while (true) {
                            val now = android.os.SystemClock.uptimeMillis()
                            val deadlines = buildList {
                                if (current.repeats && !pulling && !stepping) add(nextRepeat)
                                val holdable = current.holds.isNotEmpty() || current.onLongPress != null
                                if (holdable && !offering && !held && !swiped && !moved && flick == 0) add(holdAt)
                                if (isSpace && !cursor && !moved) add(spaceAt)
                            }
                            val wait = deadlines.minOrNull()?.let { (it - now).coerceAtLeast(1) } ?: 0L
                            val event = if (wait > 0) withTimeoutOrNull(wait) { awaitPointerEvent() } else awaitPointerEvent()
                            if (event == null) {
                                val time = android.os.SystemClock.uptimeMillis()
                                when {
                                    current.repeats && !pulling && !stepping && time >= nextRepeat -> {
                                        val words = time >= wordsFrom && current.onWordRepeat != null
                                        if (words) current.onWordRepeat?.invoke() else current.onTap()
                                        feedback(current.sound)
                                        repeated = true
                                        nextRepeat = time + when { time < wordsFrom -> 65; words -> 110; else -> 35 }
                                    }
                                    isSpace && !cursor && !moved && time >= spaceAt -> { cursor = true; anchor = start; overlay.clear() }
                                    current.holds.isNotEmpty() -> {
                                        offering = true
                                        overlay.offer(keyRect, current.holds)
                                        // Start on the option under the finger.
                                        overlay.selected = overlay.optionIndex(keyRect.center.x, unit)
                                    }
                                    current.onLongPress != null -> { held = true; current.onLongPress.invoke(); feedback(current.sound) }
                                }
                                continue
                            }
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) {
                                // A fast flick can have its only movement in the up event.
                                if (current.flicks != null) flick = flickDirection(change.position - start, 20 * unit)
                                lifted = true
                                break
                            }
                            val delta = change.position - start
                            val rootPoint = bounds.topLeft + change.position - apron
                            if (gliding) { glidePath?.add(rootPoint); overlay.glidePoint(rootPoint); continue }
                            if (cursor) {
                                val x = ((change.position.x - anchor.x) / (8 * unit)).toInt()
                                // Both caret gestures move up and down too, once started.
                                val y = ((change.position.y - anchor.y) / (24 * unit)).toInt()
                                if (x != 0 || y != 0) {
                                    anchor = Offset(anchor.x + x * 8 * unit, anchor.y + y * 24 * unit)
                                    overlay.onCursor(x, y)
                                }
                                continue
                            }
                            if (current.repeats && current.onSwipeUp != null) {
                                val stepper = current.onDeleteStep
                                if (!pulling && !stepping) {
                                    val swapped = stepper != null && overlay.deleteSwipeSwapped()
                                    val up = delta.y <= -30 * unit && abs(delta.x) < 30 * unit
                                    val left = delta.x <= -20 * unit && abs(delta.x) > abs(delta.y) * 1.2f
                                    // Up steps when swapped, else clears; left the other.
                                    if ((up && swapped) || (left && !swapped && stepper != null)) {
                                        stepping = true; stepAnchor = change.position
                                        overlay.pullDelete(keyRect, leftward = left, steps = true)
                                        current.onDeleteStepsBegin?.invoke()
                                        if (left) { overlay.deleteReach = -delta.x; stepper?.invoke(-1) }
                                    } else if (up || (left && swapped)) {
                                        pulling = true; pullLeftward = left
                                        overlay.pullDelete(keyRect, leftward = left)
                                    }
                                }
                                if (stepping && stepper != null) {
                                    overlay.deleteReach = (start.x - change.position.x).coerceAtLeast(0f)
                                    val x = ((change.position.x - stepAnchor.x) / (8 * unit)).toInt()
                                    if (x != 0) {
                                        stepAnchor = Offset(stepAnchor.x + x * 8 * unit, stepAnchor.y)
                                        stepper(x)
                                    }
                                }
                                if (pulling) overlay.deleteArmed = if (pullLeftward) delta.x <= -18 * unit && abs(delta.y) < 80 * unit
                                    else delta.y <= -18 * unit && abs(delta.x) < 80 * unit
                                continue
                            }
                            if (offering) {
                                overlay.selected = overlay.optionIndex(bounds.left + change.position.x - apron.x, unit)
                                continue
                            }
                            if (held) continue
                            if (kotlin.math.hypot(delta.x, delta.y) > 12 * unit) moved = true
                            val path = glidePath
                            if (path != null) {
                                if (overlay.activePointers == 1) {
                                    path.add(rootPoint)
                                    if (overlay.startsGlide(keyRect, point, rootPoint, current.letter, touched.letter, unit)) {
                                        pressed = false
                                        overlay.borrowedPress = null
                                        gliding = true
                                        overlay.clear()
                                        overlay.trail.clear()
                                        path.forEach(overlay::glidePoint)
                                        continue
                                    }
                                } else glidePath = null // A second finger makes this a tap.
                            }
                            if (current.flicks != null) {
                                flick = flickDirection(delta, 20 * unit)
                                val shown = current.flicks.getOrNull(flick)?.takeIf { it.isNotBlank() }
                                if (shown != null && (flick > 0 || current.previewFlickCenter)) {
                                    overlay.bubble(keyRect, shown, alternate = true)
                                } else overlay.clear()
                                continue
                            }
                            // A sideways swipe on any other key moves the caret, as on iOS.
                            if (!current.repeats && !swiped && glidePath == null && abs(delta.x) >= 60 * unit && abs(delta.x) > abs(delta.y) * 1.6f
                                && overlay.allowsSwipeCursor()) {
                                cursor = true; anchor = change.position
                                overlay.clear()
                                overlay.onCursor(if (delta.x > 0) 1 else -1, 0)
                                continue
                            }
                            val options = current.swipeOptions
                            if (options != null) {
                                // Up-left or up-right: steeper than flat, either side.
                                val up = delta.y < -threshold && abs(delta.y) * 1.6f > abs(delta.x)
                                val side = if (delta.x > 0) 1 else 0
                                if (up != swiped || (up && side != swipeSide)) {
                                    swiped = up; swipeSide = side
                                    if (up) overlay.bubble(keyRect, options.getOrElse(side) { "" }, alternate = true) else overlay.clear()
                                }
                            } else if (current.onSwipeUp != null) {
                                val up = (if (current.pullDown) delta.y else -delta.y) > threshold && abs(delta.y) > abs(delta.x)
                                if (up != swiped) {
                                    swiped = up
                                    if ((current.preview && overlay.previews) || up) overlay.bubble(keyRect, if (up) current.hint ?: current.label else current.label, alternate = up)
                                    if (!up && !(current.preview && overlay.previews)) overlay.clear()
                                }
                            }
                        }
                        if (gliding) {
                            if (lifted) glidePath?.let { overlay.onGlideEnd(it.toList()) }
                            return@awaitEachGesture
                        }
                        if (!lifted) { overlay.clear(); return@awaitEachGesture }
                        val chosen = flick
                        flick = 0
                        val option = if (offering) current.holds.getOrNull(overlay.selected) else null
                        val clearLine = pulling && overlay.deleteArmed
                        if (pulling || stepping || offering || cursor || held) overlay.clear()
                        else overlay.clearAfter(scope, KeyboardPrefs.PREVIEW_DWELL_MS)
                        if (pulling) { if (clearLine) current.onSwipeUp?.invoke(); return@awaitEachGesture }
                        if (stepping) return@awaitEachGesture
                        when {
                            cursor || held -> {}
                            offering -> option?.let { current.onHold?.invoke(it) }
                            current.flicks != null -> if (current.flicks.getOrNull(chosen)?.isNotBlank() == true) {
                                current.onFlick?.invoke(chosen)
                                if (chosen == 0) hit?.let { overlay.onLetterTap(it, point) }
                            }
                            swiped && current.swipeOptions != null -> current.onSwipeOption?.invoke(swipeSide)
                            swiped -> current.onSwipeUp?.invoke()
                            repeated -> {}
                            touched.guardedTap && !allowGuardedTap -> {}
                            else -> { current.onTap(); hit?.let { overlay.onLetterTap(it, point) } }
                        }
                    } finally {
                        pressed = false
                        if (borrowed != null) overlay.borrowedPress = null
                        overlay.releaseLetter(down.id)
                        overlay.activePointers = (overlay.activePointers - 1).coerceAtLeast(0)
                    }
                }
            }
            .padding(metrics.h(apronPt.left), metrics.v(apronPt.top), metrics.h(apronPt.right), metrics.v(apronPt.bottom))
            .clearAndSetSemantics {
                role = Role.Button
                description?.let { contentDescription = translate(it, locale) }
                onClick {
                    feedback(spec.sound)
                    val flickAction = spec.onFlick
                    if (flickAction == null) spec.onTap() else flickAction(0)
                    true
                }
                spec.onLongPress?.let { hold -> onLongClick { hold(); true } }
                customActions = buildList {
                    fun addAction(label: String, action: () -> Unit) {
                        add(CustomAccessibilityAction(translate(label, locale)) { feedback(spec.sound); action(); true })
                    }
                    spec.onFlick?.let { flickAction ->
                        spec.flicks?.forEachIndexed { index, value ->
                            if (index > 0 && value.isNotBlank()) addAction(value) { flickAction(index) }
                        }
                    }
                    spec.onHold?.let { choose -> spec.holds.filter { it != spec.label }.forEach { addAction(it) { choose(it) } } }
                    spec.onWordRepeat?.let { addAction("前一词", it) }
                    if (spec.swipeOptions != null) {
                        spec.swipeOptions?.forEachIndexed { index, title -> addAction(title) { spec.onSwipeOption?.invoke(index) } }
                    } else spec.onSwipeUp?.let { swipe -> addAction(spec.hint ?: "上滑清空", swipe) }
                }
            }
            .onGloballyPositioned {
                bounds = it.boundsInRoot()
                spec.letter?.let { letter -> overlay.letters.getOrPut(letter) { LetterSlot(bounds, spec) }.apply { rect = bounds; this.spec = spec } }
            }
            .drawBehind {
                drawRoundRect(Color.Black.copy(alpha = (art?.shadow ?: 0.30f) * (art?.keyOpacity ?: 1f)), Offset(0f, shadow), size, CornerRadius(radius))
                drawRoundRect(background, Offset.Zero, size, CornerRadius(radius), alpha = art?.keyOpacity ?: 1f)
            },
        contentAlignment = Alignment.Center,
    ) {
        if (image == null) KeyFace(spec, metrics, colors, flick, placed.h)
        else {
            androidx.compose.foundation.Image(image, null, Modifier.fillMaxSize().padding(2.dp))
            when {
                imageRole == "language" -> Icon(KeyIcon.Globe, colors.text, metrics.v(12f), Modifier.align(Alignment.BottomEnd))
                spec.sound == KeySound.Space && !art.spaceCaption -> Unit
                spec.sound == KeySound.Return && art.returnIcon -> Icon(KeyIcon.Return, colors.text, metrics.v(18f))
                art.caption == "hidden" -> Unit
                spec.icon != null || spec.repeats -> Unit
                spec.letter == null || spec.pad -> KeyFace(spec, metrics, colors, flick, placed.h)
                else -> Text(spec.label, Modifier.align(if (art.caption == "corner") Alignment.BottomEnd else Alignment.BottomCenter)
                    .padding(2.dp), color = colors.text, fontSize = metrics.sp(11f), maxLines = 1)
            }
        }
    }
}

@Composable
private fun KeyFace(spec: KeySpec, metrics: Metrics, colors: Palette, flick: Int, height: Float) {
    val textColor = when {
        spec.accent -> colors.onAccent
        spec.highlighted -> colors.accent
        else -> colors.text
    }.let { if (spec.dimmed) it.copy(alpha = it.alpha * 0.35f) else it }
    val flicks = spec.flicks
    if (flicks != null) {
        // The centre kana with its four flick kana around it
        // (KeyboardKey.layoutFlickLabels): hints of 8–11 pt, each in a box
        // 3 pt in from the side edges and 2 pt from the top and bottom.
        Box(Modifier.fillMaxSize()) {
            val points = (height * 0.24f).coerceIn(8f, 11f)
            val small = metrics.sp(points)
            val boxW = metrics.h(points + 4f)
            val boxH = metrics.v(points + 2f)
            val hint = colors.flickHint
            Text(if (flick == 0) spec.label else flicks.getOrElse(flick) { "" }.ifBlank { spec.label }, Modifier.align(Alignment.Center), color = textColor, fontSize = metrics.sp(spec.fontSize))
            if (flick == 0 && spec.flickHints) {
                val cell = @Composable { text: String, modifier: Modifier ->
                    Box(modifier.size(boxW, boxH), contentAlignment = Alignment.Center) {
                        Text(text, color = hint, fontSize = small, maxLines = 1, softWrap = false)
                    }
                }
                cell(flicks.getOrElse(1) { "" }, Modifier.align(Alignment.CenterStart).padding(start = metrics.h(3f)))
                cell(flicks.getOrElse(2) { "" }, Modifier.align(Alignment.TopCenter).padding(top = metrics.v(2f)))
                cell(flicks.getOrElse(3) { "" }, Modifier.align(Alignment.CenterEnd).padding(end = metrics.h(3f)))
                cell(flicks.getOrElse(4) { "" }, Modifier.align(Alignment.BottomCenter).padding(bottom = metrics.v(2f)))
            }
        }
        return
    }
    Box(Modifier.fillMaxSize()) {
        // With a hint above it, the label sits a little lower, as on iOS.
        val nudge = when {
            spec.hint != null && spec.footnote != null -> Modifier
            spec.hint != null -> Modifier.padding(top = metrics.v(7f))
            // KeyboardKey.layoutSubviews: the title centre at 42% with a footnote below.
            spec.footnote != null -> Modifier.padding(bottom = metrics.v(7f))
            else -> Modifier
        }
        val toggle = spec.toggle
        when {
            toggle != null -> LanguageCapsule(toggle.first, toggle.second, metrics, colors, Modifier.align(Alignment.Center).then(nudge))
            spec.icon != null && spec.label.isNotEmpty() -> {
                // KeyboardEditPanel: the symbol over its title on a narrow key.
                val title = @Composable { FitText(tr(spec.label), textColor, metrics.sp(spec.fontSize), 0.6f) }
                if (spec.stacked) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(spec.icon, textColor, metrics.v(20f)); Spacer(Modifier.height(2.dp)); title()
                } else Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                    Icon(spec.icon, textColor, metrics.v(20f)); Spacer(Modifier.width(6.dp)); title()
                }
            }
            spec.icon != null -> Icon(spec.icon, textColor, metrics.v(24f), Modifier.align(Alignment.Center))
            else -> FitText(
                if (spec.utility || spec.sound == KeySound.Space) tr(spec.label) else spec.label, textColor, metrics.sp(spec.fontSize), 0.6f, Modifier.align(Alignment.Center).then(nudge).padding(horizontal = 2.dp),
                fontWeight = if (spec.medium) FontWeight.Medium else FontWeight.Normal,
            )
        }
        if (spec.hint != null) Text(
            spec.hint, Modifier.align(Alignment.TopCenter).padding(top = metrics.v(2f)),
            color = colors.hint, fontSize = metrics.sp(9f), maxLines = 1,
        )
        // KeyboardKey.footnoteLabel: 9 pt along the bottom, shrinking to fit.
        if (spec.footnote != null) FitText(
            spec.footnote, colors.hint, metrics.sp(9f), 0.6f,
            Modifier.align(Alignment.BottomCenter).padding(start = 1.dp, end = 1.dp, bottom = metrics.v(2f)),
        )
        // CangjieKeycapView's badge: 9 pt medium, 3 pt in from the right and 2 from the bottom.
        if (spec.corner != null) Text(
            spec.corner, Modifier.align(Alignment.BottomEnd).padding(end = metrics.h(3f), bottom = metrics.v(2f)),
            color = colors.hint, fontSize = metrics.sp(9f), fontWeight = FontWeight.Medium, maxLines = 1,
        )
    }
}

/** iOS's 中/A capsule: both glyphs, the active one in a filled circle. */
@Composable
private fun LanguageCapsule(own: String, english: Boolean, metrics: Metrics, colors: Palette, modifier: Modifier) {
    val cell = metrics.v(18f)
    Row(
        modifier.clip(RoundedCornerShape(cell)).drawBehind {
            drawRoundRect(colors.secondary, cornerRadius = CornerRadius(size.height / 2),
                style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
        }.padding(1.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for ((glyph, active) in listOf(own to !english, "A" to english)) Box(
            Modifier.size(cell).clip(RoundedCornerShape(cell)).background(if (active) colors.text else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) { Text(glyph, color = if (active) colors.board else colors.secondary, fontSize = metrics.sp(11f), maxLines = 1) }
    }
}

/** The pressed key's bubble, or the options of a held key. */
@Composable
fun OverlayLayer(overlay: KeyOverlay, metrics: Metrics, colors: Palette) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    overlay.deleteKey?.let { DeletePrompt(it, overlay, metrics, colors); return }
    val rect = overlay.rect
    val text = overlay.text
    val options = overlay.options
    if (text == null && options.isEmpty()) return
    // Previews and option rows are opaque cards in the key colour.
    val card = colors.key.copy(alpha = 1f)
    with(density) {
        val pt = metrics.h(1f).toPx()
        val ptV = metrics.v(1f).toPx()
        if (options.isNotEmpty()) {
            // KeyHoldOptionsPopup: cells 30–44 pt wide in a 4 pt padded card,
            // at least 44 pt tall, 6 pt above the key, the first cell over it.
            val padding = overlay.holdPadding(pt)
            val cell = overlay.holdCell(pt)
            val width = cell * options.size + padding * 2
            val height = maxOf(44 * ptV, rect.height + 8 * ptV)
            val left = overlay.optionsLeft(pt) - padding
            val top = (rect.top - height - 6 * ptV).coerceAtLeast(2f)
            Row(
                Modifier.zIndex(10f).offset { IntOffset(left.roundToInt(), top.roundToInt()) }
                    .size(width.toDp(), height.toDp())
                    .drawBehind {
                        val r = CornerRadius(10 * pt)
                        drawRoundRect(Color.Black.copy(alpha = 0.12f), Offset(0f, 3 * ptV), size, r)
                        drawRoundRect(card, Offset.Zero, size, r)
                    }
                    .padding(padding.toDp()),
            ) {
                options.forEachIndexed { index, option ->
                    val chosen = index == overlay.selected
                    Box(
                        Modifier.size(cell.toDp(), (height - padding * 2).toDp())
                            .clip(RoundedCornerShape((7 * pt).toDp())).background(if (chosen) colors.accent else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) { FitText(option, if (chosen) colors.onAccent else colors.text, metrics.sp(24f), 0.6f) }
                }
            }
        } else if (text != null) {
            // KeyboardKey.showPreview: 8 pt wider than the key on each side,
            // 44 pt tall, 4 pt above it; a swipe-up symbol or flick kana in
            // the accent, a little smaller and heavier.
            val width = rect.width + 16 * pt
            val height = 44 * ptV
            val x = (rect.left - 8 * pt).coerceIn(0f, (overlay.rootWidth - width).coerceAtLeast(0f))
            val y = (rect.top - 48 * ptV).coerceAtLeast(0f)
            val alternate = overlay.alternate
            Box(
                Modifier.zIndex(10f).offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                    .size(width.toDp(), height.toDp())
                    .drawBehind {
                        val r = CornerRadius(8 * pt)
                        drawRoundRect(Color.Black.copy(alpha = 0.15f), Offset(0f, 2 * ptV), size, r)
                        drawRoundRect(card, Offset.Zero, size, r)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text, color = if (alternate) colors.accent else colors.text, maxLines = 1,
                    fontSize = metrics.sp(if (text.length > 2) 20f else if (alternate) 27f else 30f),
                    fontWeight = if (alternate) FontWeight.Medium else FontWeight.Normal,
                )
            }
        }
    }
}

/** KeyboardDeletePrompt.swift: a pill track grown out of the held ⌫, up
 *  with a caption beside it or left with a caption above it. Clearing, it
 *  fills with the accent once a release clears; stepping through
 *  characters it never fills, and the caption shows what the swipe took. */
@Composable
private fun DeletePrompt(key: Rect, overlay: KeyOverlay, metrics: Metrics, colors: Palette) {
    val density = LocalDensity.current
    val steps = overlay.deleteSteps
    val armed = overlay.deleteArmed && !steps
    val leftward = overlay.deleteLeftward
    val caption = when {
        steps -> overlay.deleteStepsTaken().let { taken ->
            if (taken.isEmpty()) tr("左右滑动逐字删除")
            else trFmt("删除 %s", if (taken.length > 12) taken.take(12) + "…" else taken)
        }
        armed -> tr("松手清空")
        leftward -> tr("左滑清空")
        else -> tr("上滑清空")
    }
    // Light accents (midnight) take dark ink when filled.
    val ink = if (colors.accent.luminance() > 0.6f) Color.Black else Color.White
    val fill = if (armed) colors.accent else colors.key
    with(density) {
        val trackModifier = Modifier.clip(RoundedCornerShape(50)).background(fill)
            .drawBehind { drawRoundRect(colors.accent, cornerRadius = CornerRadius(size.minDimension / 2), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx())) }
        val captionBox: @Composable (Modifier) -> Unit = { modifier ->
            Box(modifier.height(30.dp), contentAlignment = Alignment.CenterEnd) {
                Box(
                    Modifier.drawBehind {
                        drawRoundRect(Color.Black.copy(alpha = 0.12f), Offset(0f, 2.dp.toPx()), size, CornerRadius(15.dp.toPx()))
                    }.clip(RoundedCornerShape(15.dp)).background(fill).padding(horizontal = 12.dp).height(30.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(caption, color = if (armed) ink else colors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
        if (leftward) {
            // Along the key's row, its right end the key; the caption above, right-aligned.
            val room = minOf(key.right, metrics.h(240f).toPx())
            val length = if (steps) minOf(room, key.width + overlay.deleteReach) else room
            val left = key.right - length
            Box(
                Modifier.zIndex(10f).offset { IntOffset(left.roundToInt(), key.top.roundToInt()) }
                    .size(length.toDp(), key.height.toDp()).then(trackModifier),
            ) {
                if (length >= key.width + 30.dp.toPx()) {
                    Icon(if (armed) KeyIcon.Eraser else KeyIcon.ChevronLeft, if (armed) ink else colors.accent, 18.dp,
                        Modifier.align(Alignment.CenterStart).padding(start = 12.dp))
                }
                Icon(KeyIcon.Backspace, if (armed) ink else colors.text, 22.dp,
                    Modifier.align(Alignment.CenterEnd).padding(end = ((key.width.toDp().value - 22f) / 2).dp))
            }
            captionBox(Modifier.zIndex(10f).offset { IntOffset(0, (key.top - 8.dp.toPx() - 30.dp.toPx()).roundToInt()) }
                .width(key.right.toDp()))
            return@with
        }
        val top = maxOf(4.dp.toPx(), key.top - key.height - 8.dp.toPx())
        val trackHeight = key.bottom - top
        val reach = trackHeight - key.height
        Box(
            Modifier.zIndex(10f).offset { IntOffset(key.left.roundToInt(), top.roundToInt()) }
                .size(key.width.toDp(), trackHeight.toDp()).then(trackModifier),
        ) {
            Icon(if (armed) KeyIcon.Eraser else KeyIcon.ChevronUp, if (armed) ink else colors.accent, 18.dp,
                Modifier.align(Alignment.TopCenter).padding(top = maxOf(6f, (reach.toDp().value - 18f) / 2).dp))
            Icon(KeyIcon.Backspace, if (armed) ink else colors.text, 22.dp,
                Modifier.align(Alignment.BottomCenter).padding(bottom = ((key.height.toDp().value - 22f) / 2).dp))
        }
        // The caption, to the left of the track at the arrow's height.
        val arrowMid = top + maxOf(6.dp.toPx(), (reach - 18.dp.toPx()) / 2) + 9.dp.toPx()
        captionBox(Modifier.zIndex(10f).offset { IntOffset(0, (arrowMid - 15.dp.toPx()).roundToInt()) }
            .width((key.left - 8.dp.toPx()).toDp()))
    }
}

/** 0 centre, 1 left, 2 up, 3 right, 4 down. */
fun flickDirection(delta: Offset, threshold: Float): Int = when {
    delta.getDistance() < threshold -> 0
    abs(delta.x) > abs(delta.y) -> if (delta.x < 0) 1 else 3
    else -> if (delta.y < 0) 2 else 4
}

/** Text sizes follow the keyboard's width like iOS points, ignoring the
 *  system font scale so labels fit their keys. */
/** One line that shrinks to fit its width, down to [minScale] of its size:
 *  UILabel's adjustsFontSizeToFitWidth with minimumScaleFactor. */
@Composable
fun FitText(
    text: String, color: Color, fontSize: TextUnit, minScale: Float, modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null, textAlign: TextAlign = TextAlign.Center,
) = androidx.compose.foundation.text.BasicText(
    text, modifier, style = androidx.compose.ui.text.TextStyle(color = color, fontSize = fontSize, fontWeight = fontWeight, textAlign = textAlign),
    maxLines = 1, softWrap = false,
    autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(
        minFontSize = fontSize * minScale, maxFontSize = fontSize, stepSize = (fontSize.value / 40f).coerceAtLeast(0.25f).let { androidx.compose.ui.unit.TextUnit(it, fontSize.type) }),
)

@Composable
fun Metrics.sp(points: Float): TextUnit =
    with(LocalDensity.current) { (points * minOf(scale, 1.1f) * maxOf(shrink, 0.8f) * fontScale.coerceIn(0.9f, 1.25f)).dp.toSp() }

/** GlideTrailLayer: a line through the finger's recent points, 6 dp wide at
 *  the head and thinning to nothing over 0.2 s, at 75% as a whole so the
 *  round joins do not darken. */
@Composable
fun BoxScope.GlideTrailLayer(overlay: KeyOverlay, colors: Palette) {
    val trail = overlay.trail
    if (trail.isEmpty()) return
    var now by remember { mutableStateOf(android.os.SystemClock.uptimeMillis()) }
    LaunchedEffect(Unit) {
        while (trail.isNotEmpty()) {
            androidx.compose.runtime.withFrameMillis { }
            now = android.os.SystemClock.uptimeMillis()
            // Keep one older point so the tail ends at the cut-off, not short of it.
            val firstAlive = trail.indexOfFirst { now - it.second < GLIDE_TRAIL_MS }
            if (firstAlive < 0) trail.clear() else if (firstAlive > 1) trail.removeRange(0, firstAlive - 1)
        }
    }
    val maxWidth = with(LocalDensity.current) { 6.dp.toPx() }
    androidx.compose.foundation.Canvas(
        // matchParentSize: the trail must not make the keyboard any taller.
        Modifier.matchParentSize().zIndex(9f).graphicsLayer {
            alpha = 0.75f
            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
        },
    ) {
        val points = trail.toList()
        fun width(i: Int) = maxWidth * (1f - (now - points[i].second).toFloat() / GLIDE_TRAIL_MS).coerceAtLeast(0f)
        for (i in 1 until points.size) {
            val w = (width(i - 1) + width(i)) / 2
            if (w <= 0.1f) continue
            drawLine(colors.accent, points[i - 1].first, points[i].first, w, androidx.compose.ui.graphics.StrokeCap.Round)
        }
        val head = width(points.lastIndex)
        if (head > 0f) drawCircle(colors.accent, head / 2, points.last().first)
    }
}

/** KeyboardView.glideTrailLifetime. */
const val GLIDE_TRAIL_MS = 200L
