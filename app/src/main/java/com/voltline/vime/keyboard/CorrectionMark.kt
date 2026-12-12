package com.voltline.vime.keyboard

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Which late correction last played, and when (KeyboardCandidateButton's
 *  playedCorrection): pooled cells rebuild the same list, and each
 *  correction plays once; its changed characters stay blue for
 *  [CORRECTED_TEXT_MS] from then. */
object CorrectionPlayback {
    var id: Int? = null
    var at: Long = 0L

    /** Claims [id] for the cell about to play it; false when it already played. */
    fun claim(id: Int): Boolean {
        if (this.id == id) return false
        this.id = id; at = android.os.SystemClock.uptimeMillis()
        return true
    }

    /** How long ago [id] played, or null when it never did. */
    fun elapsed(id: Int): Long? = if (this.id == id) android.os.SystemClock.uptimeMillis() - at else null
}

const val CORRECTED_TEXT_MS = 1200L
/** The changed characters' fade back to the text colour. */
const val CORRECTED_FADE_MS = 400

/** VimeCorrectionMarkView.side. */
val CorrectionMarkSide = 13.dp

/** Brand blue around the hue wheel, at matched lightness and chroma. */
private val sweep = listOf(0x2474F5, 0x7C5CF2, 0xE0529C, 0xF0605A, 0xF5A524).map { androidx.compose.ui.graphics.Color(0xFF000000 or it.toLong()) }

private val drawEasing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
private val popEasing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
private val sweepEasing = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f)
private val appearEasing = CubicBezierEasing(0f, 0f, 0.58f, 1f)

/** Whether the system asks for no animation (iOS's Reduce Motion). */
@Composable
fun reducesMotion(): Boolean {
    val context = LocalContext.current
    return remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

/** The small Vime mark on a lead a late correction replaced: the V redraws
 *  while a band of colours sweeps across it and settles on brand blue, and
 *  the cursor bar pops in. It then stays, showing the lead was changed.
 *  [play] runs the animation; otherwise the settled mark is drawn. */
@Composable
fun CorrectionMark(play: Boolean, modifier: Modifier = Modifier) {
    val still = reducesMotion()
    // Milliseconds into the animation; 1000 is settled.
    val time = remember { Animatable(if (play && !still) 0f else 1000f) }
    LaunchedEffect(play) {
        if (play && !still) {
            time.snapTo(0f)
            time.animateTo(1000f, tween(1000, easing = LinearEasing))
        }
    }
    Canvas(modifier.size(CorrectionMarkSide)) {
        val t = time.value
        val side = size.width
        val unit = side / 100f
        fun phase(start: Float, duration: Float) = ((t - start) / duration).coerceIn(0f, 1f)

        // Appear: fade and grow from 0.6 over 0.2 s, ease out.
        val appear = appearEasing.transform(phase(0f, 200f))
        // Four widths of colour slide left under the strokes: the visible
        // quarter starts on the band and ends on its blue tail.
        val left = -3f * side * sweepEasing.transform(phase(0f, 900f))
        val blue = VimeBlue
        val brush = Brush.horizontalGradient(
            0f to sweep[0], 0.15f to sweep[1], 0.3f to sweep[2], 0.45f to sweep[3], 0.6f to sweep[4], 0.72f to blue, 1f to blue,
            startX = left, endX = left + 4f * side,
        )
        val width = 10.5f * unit
        val stroke = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)

        scale(0.6f + 0.4f * appear) {
            val alpha = appear
            // The V, drawn from its start over 0.38 s.
            val v = Path().apply {
                moveTo(25f * unit, 35f * unit); lineTo(46f * unit, 69f * unit); lineTo(75f * unit, 28f * unit)
            }
            val drawn = drawEasing.transform(phase(0f, 380f))
            if (drawn >= 1f) drawPath(v, brush, alpha = alpha, style = stroke)
            else if (drawn > 0f) {
                val measure = PathMeasure().apply { setPath(v, false) }
                val part = Path()
                measure.getSegment(0f, measure.length * drawn, part, true)
                drawPath(part, brush, alpha = alpha, style = stroke)
            }
            // The cursor bar pops in from 0.16 s: 0 → 1.25 → 1 across.
            val u = popEasing.transform(phase(160f, 420f))
            val pop = if (t < 160f) 0f else if (u <= 0.8f) 1.25f * u / 0.8f else 1.25f - 0.25f * (u - 0.8f) / 0.2f
            // The whole bar layer scales across its centre, caps included.
            if (pop > 0f) scale(pop, 1f, pivot = Offset(71f * unit, 69f * unit)) {
                drawLine(brush, Offset(65f * unit, 69f * unit), Offset(77f * unit, 69f * unit), width, StrokeCap.Round, alpha = alpha)
            }
        }
    }
}
