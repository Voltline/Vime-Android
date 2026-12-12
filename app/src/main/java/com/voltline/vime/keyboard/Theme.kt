package com.voltline.vime.keyboard

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.voltline.vime.ime.KeyboardTheme
import com.voltline.vime.ime.KeyboardPrefs

/** Colours of iOS's KeyboardTheme+Colors.swift. */
@Immutable
data class Palette(
    val board: Color, val key: Color, val utility: Color, val pressed: Color,
    val text: Color, val accent: Color, val divider: Color, val dark: Boolean,
    val highContrast: Boolean = false,
) {
    fun withContrast(): Palette {
        val ink = if (dark) Color.White else Color.Black
        return copy(text = ink, divider = ink.copy(alpha = 0.8f), highContrast = true,
            accent = if (dark) Color(0xFF97CEFF) else Color(0xFF003EAD))
    }

    /** UIKit's secondaryLabel (KeyboardPalette.secondaryText). */
    val secondary: Color get() = if (highContrast) text.copy(alpha = .88f) else if (dark) Color(235, 235, 245).copy(alpha = 0.6f) else Color(60, 60, 67).copy(alpha = 0.6f)
    /** UIKit's separator (KeyboardPalette.separator). */
    val separator: Color get() = if (dark) Color(84, 84, 88).copy(alpha = 0.6f) else Color(60, 60, 67).copy(alpha = 0.29f)
    /** The swipe-up symbol in a letter key's corner (KeyboardKey.hintLabel). */
    val hint: Color get() = if (highContrast) text else Color(0.63f, 0.63f, 0.63f)
    /** The kana pad's four flick hints (KeyboardKey.layoutFlickLabels). */
    val flickHint: Color get() = if (highContrast) text else text.copy(alpha = 0.45f)
    val onAccent: Color get() = if (highContrast && dark) Color.Black else Color.White
}

private fun white(level: Float) = Color(level, level, level)
private fun rgb(r: Int, g: Int, b: Int) = Color(r, g, b)
private fun rgbf(r: Float, g: Float, b: Float) = Color(r, g, b)

/** Vime's logo blue. */
val VimeBlue = rgb(36, 116, 245)

@Composable
fun palette(theme: KeyboardTheme): Palette {
    val dark = theme == KeyboardTheme.Midnight || isSystemInDarkTheme()
    val text = if (dark) Color.White else Color.Black
    val pressed = if (dark) white(0.40f) else white(0.85f)
    val divider = if (dark) rgb(0x2D, 0x2D, 0x2D) else Color.Black.copy(alpha = 0.12f)
    return when (theme) {
        KeyboardTheme.System -> if (dark) Palette(white(0.12f), white(0.28f), white(0.21f), pressed, text, VimeBlue, divider, true)
            else Palette(rgb(232, 233, 236), Color.White, rgb(196, 200, 206), pressed, text, VimeBlue, divider, false)
        KeyboardTheme.Sakura -> {
            val accent = rgbf(0.72f, 0.18f, 0.38f)
            if (dark) Palette(rgbf(0.23f, 0.13f, 0.18f), white(0.28f), rgbf(0.33f, 0.19f, 0.25f), pressed, text, accent, divider, true)
            else Palette(rgbf(0.98f, 0.90f, 0.93f), Color.White, rgbf(0.91f, 0.74f, 0.80f), pressed, text, accent, divider, false)
        }
        KeyboardTheme.Ocean -> {
            val accent = rgbf(0.06f, 0.42f, 0.74f)
            if (dark) Palette(rgbf(0.07f, 0.16f, 0.23f), white(0.28f), rgbf(0.12f, 0.26f, 0.36f), pressed, text, accent, divider, true)
            else Palette(rgbf(0.87f, 0.94f, 0.99f), Color.White, rgbf(0.67f, 0.82f, 0.92f), pressed, text, accent, divider, false)
        }
        KeyboardTheme.Midnight -> Palette(rgb(31, 31, 31), white(0.22f), white(0.16f), white(0.40f), Color.White,
            rgbf(0.55f, 0.68f, 1f), rgb(0x2D, 0x2D, 0x2D), true)
    }
}

/** iOS's KeyboardMetrics on its 440-point basis: `h` converts horizontal
 *  units, `v` vertical ones (capped so landscape keys stay a usable height).
 *  `shrink` is how far a height limit pressed the rows below their natural
 *  size; key titles shrink with it, a little less. */
@Immutable
data class Metrics(val width: Dp, val scale: Float, val vertical: Float, val shrink: Float = 1f, val keyRadius: Float = KEY_RADIUS) {
    fun h(units: Float): Dp = (units * scale).dp
    fun v(units: Float): Dp = (units * vertical).dp
    val header: Dp get() = maxOf(44f, 56f * vertical).dp
    val keyHeight: Float get() = 46.5f
    val rowStep: Float get() = 56f
    /** The gap between rows, split above and below each row. */
    val rowGap: Float get() = rowStep - keyHeight
    val bottomInset: Float get() = 1.5f
    /** Four rows of keys. */
    val planeHeight: Dp get() = v(rowStep * 4 + bottomInset)
    val toolbarInset: Dp get() = h(12f)
    // From the header, which keeps 44dp however low the rows are pressed,
    // so its titles (简, the mode glyph) never outgrow their circles.
    val toolbarButton: Dp get() = (header.value * 34.5f / 56f).dp
    val toolbarSpacing: Dp get() = h(46f)

    /** The top of a row of keys, in vertical units. */
    fun rowTop(row: Int) = rowGap / 2 + row * rowStep

    companion object {
        /** Four rows of keys, in vertical units. */
        const val PLANE_HEIGHT = 56f * 4 + 1.5f

        /** The toolbar and four rows, in vertical units (the toolbar is at least 44 dp). */
        private const val HEADER_UNITS = 56f

        /** `maxHeight` limits the toolbar and the key rows together (the
         *  keyboard's height without the navigation bar below it). */
        fun of(width: Dp, heightScale: Float = 1.0f, maxHeight: Dp? = null): Metrics {
            val scale = width.value / 440f
            val natural = minOf(scale, 1.1f)
            var vertical = natural * heightScale.coerceIn(KeyboardPrefs.HEIGHT_RANGE)
            if (maxHeight != null) {
                // header = max(44, 56 v); plane = 225.5 v.
                val cap = maxHeight.value
                var fit = cap / (HEADER_UNITS + PLANE_HEIGHT)
                if (HEADER_UNITS * fit < 44f) fit = (cap - 44f) / PLANE_HEIGHT
                vertical = minOf(vertical, fit.coerceAtLeast(0.4f))
            }
            return Metrics(width, scale, vertical, minOf(1f, vertical / natural))
        }

        /** Letter rows: x positions on the 440 basis. */
        fun letterX(column: Int) = 5f + column * 43.8f
        const val LETTER_WIDTH = 36.8f
        val gridX = floatArrayOf(5f, 74f, 173.3f, 272.7f, 372f)
        val gridW = floatArrayOf(63f, 93.3f, 93.3f, 93.3f, 63f)
        /** The number pad's columns: the side ones 10% narrower than a fifth. */
        val numberX = floatArrayOf(5f, 84.08f, 176.69f, 269.3f, 361.92f)
        val numberW = floatArrayOf(73.08f, 86.61f, 86.61f, 86.61f, 73.08f)
    }
}

const val KEY_RADIUS = KeyboardPrefs.DEFAULT_RADIUS
