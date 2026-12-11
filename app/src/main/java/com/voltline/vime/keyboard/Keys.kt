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
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.voltline.vime.ime.KeySound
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
    /** The bubble above the key while pressed, as letter keys show. */
    val preview: Boolean = false,
    val sound: KeySound = KeySound.Standard,
    /** Repeats while held, as ⌫ does. */
    val repeats: Boolean = false,
    /** What a long press offers; the first is preselected. */
    val holds: List<String> = emptyList(),
    val onHold: ((String) -> Unit)? = null,
    val onSwipeUp: (() -> Unit)? = null,
    /** Kana flicks: centre, left, up, right, down. */
    val flicks: List<String>? = null,
    val onFlick: ((Int) -> Unit)? = null,
    /** Whether the four flick targets show around the label. */
    val flickHints: Boolean = true,
    /** The 中/A capsule: the language glyph, and whether English is on. */
    val toggle: Pair<String, Boolean>? = null,
    /** Held 0.45 s: the Send key's line break. */
    val onLongPress: (() -> Unit)? = null,
    /** A repeat held past 1.2 s takes words instead (⌫). */
    val onWordRepeat: (() -> Unit)? = null,
    /** Corner radius in points; the edit panel's keys are rounder. */
    val radius: Float = KEY_RADIUS,
    /** An icon with a title: stacked on a narrow key, side by side on a wide one. */
    val stacked: Boolean = false,
    /** A letter key's letter, for hit correction and touch calibration. */
    val letter: Char? = null,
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
    var options by mutableStateOf<List<String>>(emptyList()); private set
    var selected by mutableIntStateOf(0)
    var rootWidth = 0f

    fun bubble(at: Rect, value: String) { rect = at; text = value; options = emptyList() }
    fun offer(at: Rect, values: List<String>) { rect = at; options = values; text = null; selected = 0 }
    /** ⌫'s pull track while swiping up; armed once a release would clear. */
    var deleteKey by mutableStateOf<Rect?>(null); private set
    var deleteArmed by mutableStateOf(false)
    fun pullDelete(at: Rect) { deleteKey = at; deleteArmed = true; text = null; options = emptyList() }

    fun clear() { text = null; options = emptyList(); deleteKey = null; deleteArmed = false }

    /** Caret steps from the space bar held, or a sideways swipe on a key. */
    var onCursor: (Int, Int) -> Unit = { _, _ -> }
    /** Sideways swipes move the caret only while nothing is being composed. */
    var allowsSwipeCursor: () -> Boolean = { true }
    /** 按键预览 in the app: letter bubbles while pressed. */
    var previews = true

    /** The letter keys showing, in root pixels. */
    val letters = HashMap<Char, LetterSlot>()
    /** Resolves a letter touch: the touched letter, the point, the time since the last letter went down. */
    var resolveLetter: (Char, Offset, Long?) -> LetterHit? = { _, _, _ -> null }
    var onLetterTap: (LetterHit, Offset) -> Unit = { _, _ -> }
    var lastLetterDown: Long? = null

    /** The options strip's left edge: over the key, kept on screen. */
    fun optionsLeft(cell: Float): Float {
        val width = cell * options.size
        val preferred = if (rect.center.x > rootWidth / 2) rect.right - width else rect.left
        return preferred.coerceIn(4f, (rootWidth - width - 4f).coerceAtLeast(4f))
    }
}

/** Draws a plane of placed keys. */
@Composable
fun Plane(
    keys: List<Placed>, metrics: Metrics, colors: Palette, overlay: KeyOverlay, feedback: (KeySound) -> Unit,
    extra: @Composable BoxScope.() -> Unit = {},
) {
    Box(Modifier.size(metrics.width, metrics.planeHeight)) {
        for (key in keys) Key(key, metrics, colors, overlay, feedback)
        extra()
    }
}

@Composable
fun BoxScope.Key(placed: Placed, metrics: Metrics, colors: Palette, overlay: KeyOverlay, feedback: (KeySound) -> Unit) {
    val spec by rememberUpdatedState(placed.spec)
    val letterKey = placed.spec.letter
    DisposableEffect(letterKey) {
        onDispose { if (letterKey != null) overlay.letters.remove(letterKey) }
    }
    var pressed by remember { mutableStateOf(false) }
    var flick by remember { mutableIntStateOf(0) }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val density = LocalDensity.current
    val radius = with(density) { spec.radius.dp.toPx() }
    val shadow = with(density) { 0.8.dp.toPx() }
    val background = when {
        spec.accent -> colors.accent
        pressed && spec.flicks == null -> if (spec.utility) colors.key else colors.pressed
        spec.utility -> colors.utility
        else -> colors.key
    }
    Box(
        Modifier
            .offset(metrics.h(placed.x), metrics.v(placed.y))
            .size(metrics.h(placed.w), metrics.v(placed.h))
            .onGloballyPositioned {
                bounds = it.boundsInRoot()
                spec.letter?.let { letter -> overlay.letters.getOrPut(letter) { LetterSlot(bounds, spec) }.apply { rect = bounds; this.spec = spec } }
            }
            .drawBehind {
                drawRoundRect(Color.Black.copy(alpha = 0.30f), Offset(0f, shadow), size, CornerRadius(radius))
                drawRoundRect(background, Offset.Zero, size, CornerRadius(radius))
            }
            .pointerInput(Unit) {
                val threshold = 22.dp.toPx()
                // iOS's gesture distances are in points of the 440 basis.
                val unit = metrics.h(1f).toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val touched = spec
                    val point = bounds.topLeft + down.position
                    // iOS's KeyboardTouchSurface.beginPress: the calibrated, corrected letter.
                    val hit = touched.letter?.let { letter ->
                        val time = System.currentTimeMillis()
                        val iki = overlay.lastLetterDown?.let { time - it }?.takeIf { it in 1..1000 }
                        overlay.lastLetterDown = time
                        overlay.resolveLetter(letter, point, iki)
                    }
                    if (touched.letter == null) overlay.lastLetterDown = null
                    val slot = hit?.let { overlay.letters[it.letter] }
                    val current = slot?.spec ?: touched
                    val keyRect = slot?.rect ?: bounds
                    pressed = true
                    feedback(current.sound)
                    if ((current.preview && overlay.previews)) overlay.bubble(keyRect, current.label)
                    val start = down.position
                    val downAt = System.currentTimeMillis()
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
                    var moved = false
                    // ⌫ pulled up: iOS's line-clearing gesture.
                    var pulling = false
                    // The caret follows the finger: space held, or a sideways swipe.
                    var cursor = false
                    var anchor = start
                    flick = 0
                    while (true) {
                        val now = System.currentTimeMillis()
                        val deadlines = buildList {
                            if (current.repeats && !pulling) add(nextRepeat)
                            val holdable = current.holds.isNotEmpty() || current.onLongPress != null
                            if (holdable && !offering && !held && !swiped && !moved && flick == 0) add(holdAt)
                            if (isSpace && !cursor && !moved) add(spaceAt)
                        }
                        val wait = deadlines.minOrNull()?.let { (it - now).coerceAtLeast(1) } ?: 0L
                        val event = if (wait > 0) withTimeoutOrNull(wait) { awaitPointerEvent() } else awaitPointerEvent()
                        if (event == null) {
                            val time = System.currentTimeMillis()
                            when {
                                current.repeats && !pulling && time >= nextRepeat -> {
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
                                    val cell = keyRect.width.coerceAtLeast(1f)
                                    overlay.selected = ((keyRect.center.x - overlay.optionsLeft(cell)) / cell).toInt().coerceIn(0, current.holds.lastIndex)
                                }
                                current.onLongPress != null -> { held = true; current.onLongPress.invoke(); feedback(current.sound) }
                            }
                            continue
                        }
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) break
                        val delta = change.position - start
                        if (cursor) {
                            val x = ((change.position.x - anchor.x) / (8 * unit)).toInt()
                            val y = if (isSpace) ((change.position.y - anchor.y) / (24 * unit)).toInt() else 0
                            if (x != 0 || y != 0) {
                                anchor = Offset(anchor.x + x * 8 * unit, anchor.y + y * 24 * unit)
                                overlay.onCursor(x, y)
                            }
                            continue
                        }
                        if (current.repeats && current.onSwipeUp != null) {
                            if (!pulling && delta.y <= -30 * unit && abs(delta.x) < 30 * unit) { pulling = true; overlay.pullDelete(keyRect) }
                            if (pulling) overlay.deleteArmed = delta.y <= -18 * unit && abs(delta.x) < 80 * unit
                            continue
                        }
                        if (offering) {
                            val cell = keyRect.width.coerceAtLeast(1f)
                            val x = bounds.left + change.position.x - overlay.optionsLeft(cell)
                            overlay.selected = (x / cell).toInt().coerceIn(0, current.holds.lastIndex)
                            continue
                        }
                        if (held) continue
                        if (kotlin.math.hypot(delta.x, delta.y) > 12 * unit) moved = true
                        if (current.flicks != null) {
                            flick = flickDirection(delta, threshold)
                            val shown = current.flicks.getOrNull(flick)?.takeIf { it.isNotBlank() }
                            if (flick > 0 && shown != null) overlay.bubble(keyRect, shown) else overlay.clear()
                            continue
                        }
                        // A sideways swipe on any other key moves the caret, as on iOS.
                        if (!current.repeats && !swiped && abs(delta.x) >= 60 * unit && abs(delta.x) > abs(delta.y) * 1.6f
                            && overlay.allowsSwipeCursor()) {
                            cursor = true; anchor = change.position
                            overlay.clear()
                            overlay.onCursor(if (delta.x > 0) 1 else -1, 0)
                            continue
                        }
                        if (current.onSwipeUp != null) {
                            val up = delta.y < -threshold && abs(delta.y) > abs(delta.x)
                            if (up != swiped) {
                                swiped = up
                                if ((current.preview && overlay.previews) || up) overlay.bubble(keyRect, if (up) current.hint ?: current.label else current.label)
                                if (!up && !(current.preview && overlay.previews)) overlay.clear()
                            }
                        }
                    }
                    pressed = false
                    val chosen = flick
                    flick = 0
                    val option = if (offering) current.holds.getOrNull(overlay.selected) else null
                    val clearLine = pulling && overlay.deleteArmed
                    overlay.clear()
                    if (pulling) { if (clearLine) current.onSwipeUp?.invoke(); return@awaitEachGesture }
                    when {
                        cursor || held -> {}
                        offering -> option?.let { current.onHold?.invoke(it) }
                        current.flicks != null -> if (current.flicks.getOrNull(chosen)?.isNotBlank() == true) current.onFlick?.invoke(chosen)
                        swiped -> current.onSwipeUp?.invoke()
                        repeated -> {}
                        else -> { current.onTap(); hit?.let { overlay.onLetterTap(it, point) } }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        KeyFace(spec, metrics, colors, flick)
    }
}

@Composable
private fun KeyFace(spec: KeySpec, metrics: Metrics, colors: Palette, flick: Int) {
    val textColor = when {
        spec.accent -> colors.onAccent
        spec.highlighted -> colors.accent
        else -> colors.text
    }
    val flicks = spec.flicks
    if (flicks != null) {
        // The centre kana with its four flick kana around it.
        Box(Modifier.fillMaxSize()) {
            val small = metrics.sp(9f)
            val hint = colors.secondary
            Text(if (flick == 0) spec.label else flicks.getOrElse(flick) { "" }.ifBlank { spec.label }, Modifier.align(Alignment.Center), color = textColor, fontSize = metrics.sp(spec.fontSize))
            if (flick == 0 && spec.flickHints) {
                Text(flicks.getOrElse(1) { "" }, Modifier.align(Alignment.CenterStart).padding(start = metrics.h(7f)), color = hint, fontSize = small)
                Text(flicks.getOrElse(2) { "" }, Modifier.align(Alignment.TopCenter).padding(top = metrics.v(2f)), color = hint, fontSize = small)
                Text(flicks.getOrElse(3) { "" }, Modifier.align(Alignment.CenterEnd).padding(end = metrics.h(7f)), color = hint, fontSize = small)
                Text(flicks.getOrElse(4) { "" }, Modifier.align(Alignment.BottomCenter).padding(bottom = metrics.v(1f)), color = hint, fontSize = small)
            }
        }
        return
    }
    Box(Modifier.fillMaxSize()) {
        // With a hint above it, the label sits a little lower, as on iOS.
        val nudge = if (spec.hint != null) Modifier.padding(top = metrics.v(7f)) else Modifier
        val toggle = spec.toggle
        when {
            toggle != null -> LanguageCapsule(toggle.first, toggle.second, metrics, colors, Modifier.align(Alignment.Center).then(nudge))
            spec.icon != null && spec.label.isNotEmpty() -> {
                // KeyboardEditPanel: the symbol over its title on a narrow key.
                val title = @Composable { Text(spec.label, color = textColor, fontSize = metrics.sp(spec.fontSize), maxLines = 1) }
                if (spec.stacked) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(spec.icon, textColor, metrics.v(20f)); Spacer(Modifier.height(2.dp)); title()
                } else Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                    Icon(spec.icon, textColor, metrics.v(20f)); Spacer(Modifier.width(6.dp)); title()
                }
            }
            spec.icon != null -> Icon(spec.icon, textColor, metrics.v(24f), Modifier.align(Alignment.Center))
            else -> Text(
                spec.label, Modifier.align(Alignment.Center).then(nudge).padding(horizontal = 2.dp), color = textColor,
                fontSize = metrics.sp(spec.fontSize), maxLines = 1, textAlign = TextAlign.Center,
            )
        }
        if (spec.hint != null) Text(
            spec.hint, Modifier.align(Alignment.TopCenter).padding(top = metrics.v(2f)),
            color = colors.secondary, fontSize = metrics.sp(9f), maxLines = 1,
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
    val density = LocalDensity.current
    overlay.deleteKey?.let { DeletePrompt(it, overlay.deleteArmed, overlay.rootWidth, metrics, colors); return }
    val rect = overlay.rect
    val text = overlay.text
    val options = overlay.options
    if (text == null && options.isEmpty()) return
    val bubbleColor = if (colors.dark) colors.pressed else Color.White
    with(density) {
        if (options.isNotEmpty()) {
            val cell = rect.width
            val left = overlay.optionsLeft(cell)
            val height = rect.height
            Row(
                Modifier.zIndex(10f).offset { IntOffset(left.roundToInt(), (rect.top - height - 6.dp.toPx()).roundToInt().coerceAtLeast(0)) }
                    .clip(RoundedCornerShape(KEY_RADIUS.dp * 1.4f)).background(bubbleColor).padding(2.dp),
            ) {
                options.forEachIndexed { index, option ->
                    val chosen = index == overlay.selected
                    Box(
                        Modifier.size((cell / density.density).dp - 1.dp, (height / density.density).dp)
                            .clip(RoundedCornerShape(KEY_RADIUS.dp)).background(if (chosen) colors.accent else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) { Text(option, color = if (chosen) colors.onAccent else colors.text, fontSize = metrics.sp(22f), maxLines = 1) }
                }
            }
        } else if (text != null) {
            val prompt = text.length > 2
            val width = if (prompt) rect.width * 2.4f else rect.width * 1.45f
            val height = if (prompt) rect.height * 0.8f else rect.height * 1.15f
            val x = (rect.center.x - width / 2).coerceIn(2f, (overlay.rootWidth - width - 2f).coerceAtLeast(2f))
            val y = (rect.top - height - 4.dp.toPx()).coerceAtLeast(0f)
            Box(
                Modifier.zIndex(10f).offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                    .size((width / density.density).dp, (height / density.density).dp)
                    .drawBehind {
                        drawRoundRect(Color.Black.copy(alpha = 0.25f), Offset(0f, 1.dp.toPx()), size, CornerRadius(KEY_RADIUS.dp.toPx() * 1.4f))
                        drawRoundRect(bubbleColor, Offset.Zero, size, CornerRadius(KEY_RADIUS.dp.toPx() * 1.4f))
                    },
                contentAlignment = Alignment.Center,
            ) { Text(text, color = if (prompt) colors.accent else colors.text, fontSize = metrics.sp(if (prompt) 15f else 32f), maxLines = 1, fontWeight = FontWeight.Normal) }
        }
    }
}

/** KeyboardDeletePrompt.swift: a pill track grown up out of the held ⌫,
 *  with a caption beside it; filled with the accent once a release clears. */
@Composable
private fun DeletePrompt(key: Rect, armed: Boolean, rootWidth: Float, metrics: Metrics, colors: Palette) {
    val density = LocalDensity.current
    with(density) {
        val top = maxOf(4.dp.toPx(), key.top - key.height - 8.dp.toPx())
        val trackHeight = key.bottom - top
        val reach = trackHeight - key.height
        // Light accents (midnight) take dark ink when filled.
        val ink = if (colors.accent.luminance() > 0.6f) Color.Black else Color.White
        val fill = if (armed) colors.accent else colors.key
        Box(
            Modifier.zIndex(10f).offset { IntOffset(key.left.roundToInt(), top.roundToInt()) }
                .size(key.width.toDp(), trackHeight.toDp())
                .clip(RoundedCornerShape(50)).background(fill)
                .drawBehind { drawRoundRect(colors.accent, cornerRadius = CornerRadius(size.minDimension / 2), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx())) },
        ) {
            Icon(if (armed) KeyIcon.Eraser else KeyIcon.ChevronUp, if (armed) ink else colors.accent, 18.dp,
                Modifier.align(Alignment.TopCenter).padding(top = maxOf(6f, (reach.toDp().value - 18f) / 2).dp))
            Icon(KeyIcon.Backspace, if (armed) ink else colors.text, 22.dp,
                Modifier.align(Alignment.BottomCenter).padding(bottom = ((key.height.toDp().value - 22f) / 2).dp))
        }
        // The caption, to the left of the track at the arrow's height.
        val arrowMid = top + maxOf(6.dp.toPx(), (reach - 18.dp.toPx()) / 2) + 9.dp.toPx()
        val right = key.left - 8.dp.toPx()
        Box(
            Modifier.zIndex(10f).offset { IntOffset(0, (arrowMid - 15.dp.toPx()).roundToInt()) }.width(right.toDp()).height(30.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Box(
                Modifier.drawBehind {
                    drawRoundRect(Color.Black.copy(alpha = 0.12f), Offset(0f, 2.dp.toPx()), size, CornerRadius(15.dp.toPx()))
                }.clip(RoundedCornerShape(15.dp)).background(fill).padding(horizontal = 12.dp).height(30.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (armed) "松手清空" else "上滑清空", color = if (armed) ink else colors.text, fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

/** 0 centre, 1 left, 2 up, 3 right, 4 down. */
fun flickDirection(delta: Offset, threshold: Float): Int = when {
    abs(delta.x) < threshold && abs(delta.y) < threshold -> 0
    abs(delta.x) > abs(delta.y) -> if (delta.x < 0) 1 else 3
    else -> if (delta.y < 0) 2 else 4
}

/** Text sizes follow the keyboard's width like iOS points, ignoring the
 *  system font scale so labels fit their keys. */
@Composable
fun Metrics.sp(points: Float): TextUnit = with(LocalDensity.current) { (points * minOf(scale, 1.1f)).dp.toSp() }
