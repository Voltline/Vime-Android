package com.voltline.vime.keyboard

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
