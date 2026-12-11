package com.voltline.vime.keyboard

import kotlin.math.roundToInt
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.Alignment
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.voltline.vime.ime.KeyboardController
import com.voltline.vime.ime.Panel

/** The keyboard: shell B, rounded on top, with the navigation bar in the
 *  keyboard's colour below it. */
@Composable
fun KeyboardScreen(c: KeyboardController) {
    val colors = palette(c.prefs.theme)
    val overlay = remember { KeyOverlay() }
    overlay.onCursor = c::moveCursor
    overlay.allowsSwipeCursor = { !c.composing }
    overlay.previews = c.prefs.previews
    overlay.resolveLetter = { letter, point, iki -> c.resolveLetter(overlay, letter, point, iki) }
    overlay.onLetterTap = c::letterTapDone
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val m = Metrics.of(maxWidth)
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                .background(colors.board).padding(bottom = bottomSafeArea())
                .onSizeChanged { overlay.rootWidth = it.width.toFloat() },
        ) {
            Column(Modifier.fillMaxWidth()) {
                val feedback = { sound: com.voltline.vime.ime.KeySound -> c.feedback(sound) }
                when (c.panel) {
                    Panel.Candidates -> ExpandedCandidates(c, m, colors)
                    Panel.Symbols -> SymbolsPanel(c, m, colors)
                    Panel.Emoji -> EmojiPanel(c, m, colors)
                    Panel.Settings -> SettingsPanel(c, m, colors)
                    Panel.Clipboard -> ClipboardPanel(c, m, colors)
                    Panel.Edit -> EditPanel(c, m, colors, overlay)
                    else -> {
                        Strip(c, m, colors)
                        when (c.panel) {
                            Panel.Numbers -> if (c.prefs.nineKeyNumbers) Plane(numberPlane(c), m, colors, overlay, feedback) { OperatorRail(c, m, colors) }
                                else Plane(fullNumberPlane(c), m, colors, overlay, feedback)
                            Panel.EmojiSearch -> Plane(qwertyPlane(c, search = true), m, colors, overlay, feedback)
                            else -> when {
                                c.state.english -> Plane(qwertyPlane(c), m, colors, overlay, feedback)
                                c.usesNineKey -> Plane(nineKeyPlane(c), m, colors, overlay, feedback) { NineKeyRail(c, m, colors) }
                                c.usesKana -> Plane(kanaPlane(c), m, colors, overlay, feedback)
                                else -> Plane(qwertyPlane(c), m, colors, overlay, feedback)
                            }
                        }
                    }
                }
            }
            OverlayLayer(overlay, m, colors)
            c.forgetPrompt?.let { ForgetPromptLayer(c, it, m, colors) }
        }
    }
}

/** Room below the keys for the navigation bar. With gesture navigation the
 *  bar is short, but the system still draws its IME buttons (hide, switch
 *  keyboard) in a 48dp band, so the keys stay above that band. */
@Composable
private fun bottomSafeArea(): Dp {
    val inset = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    return if (inset > 0.dp) maxOf(inset, 48.dp) else 0.dp
}

/** iOS's KeyboardForgetPrompt: the long-pressed candidate highlighted, and
 *  a bubble under it (above it near the bottom) with each character and
 *  删除学习记录. A touch anywhere else dismisses it without typing. */
@Composable
private fun BoxScope.ForgetPromptLayer(c: KeyboardController, prompt: KeyboardController.ForgetPrompt, m: Metrics, colors: Palette) {
    val density = LocalDensity.current
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    Box(
        Modifier.matchParentSize().zIndex(20f).onSizeChanged { size = it }
            .pointerInput(prompt) { detectTapGestures(onPress = { c.dismissForget() }) },
    ) {
        if (size.width == 0) return@Box
        with(density) {
            val anchor = prompt.anchor
            val pill = minOf(anchor.height, 34.dp.toPx())
            val pillTop = anchor.center.y - pill / 2
            Box(Modifier.offset { IntOffset(anchor.left.roundToInt(), pillTop.roundToInt()) }
                .size(anchor.width.toDp(), pill.toDp()).clip(RoundedCornerShape(50)).background(colors.text.copy(alpha = 0.12f)))
            val cardHeight = 44.dp.toPx()
            val arrow = 8.dp.toPx()
            val confirmWidth = if (prompt.forget != null) 150.dp.toPx() else 0f
            val available = size.width - 16.dp.toPx()
            val count = prompt.characters.size
            val cell = if (count == 0) 0f else maxOf(30.dp.toPx(), minOf(44.dp.toPx(), (available - confirmWidth - 8.dp.toPx()) / count))
            val width = minOf(available, if (count == 0) maxOf(120.dp.toPx(), confirmWidth) else cell * count + confirmWidth + 8.dp.toPx())
            val x = (anchor.center.x - width / 2).coerceIn(8.dp.toPx(), size.width - 8.dp.toPx() - width)
            val below = pillTop + pill + 2.dp.toPx() + arrow + cardHeight <= size.height - 4.dp.toPx()
            val y = if (below) pillTop + pill + 2.dp.toPx() + arrow else pillTop - 2.dp.toPx() - arrow - cardHeight
            val fill = colors.key.copy(alpha = 1f)
            // The arrow toward the candidate.
            val tip = (anchor.center.x - x).coerceIn(12.dp.toPx() + arrow, width - 12.dp.toPx() - arrow)
            androidx.compose.foundation.Canvas(Modifier.offset { IntOffset(x.roundToInt(), (if (below) y - arrow else y + cardHeight).roundToInt()) }
                .size(width.toDp(), arrow.toDp())) {
                val path = androidx.compose.ui.graphics.Path().apply {
                    if (below) { moveTo(tip - arrow, arrow); lineTo(tip, 0f); lineTo(tip + arrow, arrow) }
                    else { moveTo(tip - arrow, 0f); lineTo(tip, arrow); lineTo(tip + arrow, 0f) }
                    close()
                }
                drawPath(path, fill)
            }
            Row(
                Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.size(width.toDp(), cardHeight.toDp())
                    .shadow(8.dp, RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp)).background(fill)
                    .padding(start = if (count == 0) 0.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                prompt.characters.forEachIndexed { offset, character ->
                    Box(Modifier.size(cell.toDp(), cardHeight.toDp()).pointerInput(offset) { detectTapGestures { c.chooseCandidateCharacter(offset) } },
                        contentAlignment = Alignment.Center) { Text(character, color = colors.text, fontSize = 22.sp, maxLines = 1) }
                }
                if (prompt.forget != null) Box(
                    Modifier.weight(1f).fillMaxHeight().pointerInput(Unit) { detectTapGestures { c.confirmForget() } },
                    contentAlignment = Alignment.Center,
                ) { Text("删除学习记录", color = Color(0xFFFF3B30), fontSize = 16.sp, maxLines = 1) }
            }
        }
    }
}
