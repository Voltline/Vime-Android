package com.voltline.vime.app

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltline.vime.keyboard.Icon
import com.voltline.vime.keyboard.KeyIcon

/** DeleteSwipeDemoView.swift: a looping demo of ⌫'s two swipes under the
 *  setting that picks their directions. Ten seconds a loop: the stepwise
 *  swipe takes three characters and gives one back, then the other swipe
 *  clears the line. The tracks and captions mirror the keyboard's prompt. */
@Composable
fun DeleteSwipeDemo(swapped: Boolean, colors: AppColors) {
    val context = LocalContext.current
    val reduceMotion = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    var t by remember { mutableFloatStateOf(0.2f) }
    if (!reduceMotion) LaunchedEffect(Unit) {
        while (true) withFrameMillis { t = (it % LOOP_MS).toFloat() / LOOP_MS }
    }
    val f = DemoFrame(t.toDouble(), swapped)
    val accent = colors.tint
    val sample = tr("明天一起吃饭吗")
    val shown = if (f.cleared) "" else sample.dropLast(f.taken)
    val description = tr(if (swapped) "↑ 上滑" else "← 左滑") + " " + tr("逐字删除：滑过几个字删几个，往回滑可恢复") + "\n" +
        tr(if (swapped) "← 左滑" else "↑ 上滑") + " " + tr("清空：先清空待选区，没有待选区时删除这一行")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.fill).padding(12.dp)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        Row(
            Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(8.dp)).background(colors.card)
                .padding(horizontal = 12.dp).alpha(f.textOpacity.toFloat()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.material3.Text(shown, color = colors.text, fontSize = 18.sp, maxLines = 1)
            Box(Modifier.width(2.dp).height(20.dp).alpha(if (t % 0.1f < 0.05f) 1f else 0f).background(accent))
        }
        Spacer(Modifier.height(10.dp))
        DemoKeyboard(f, sample, swapped, colors)
        Spacer(Modifier.height(10.dp))
        Legend(tr(if (swapped) "↑ 上滑" else "← 左滑"), tr("逐字删除：滑过几个字删几个，往回滑可恢复"), f.stepsLit, colors)
        Spacer(Modifier.height(10.dp))
        Legend(tr(if (swapped) "← 左滑" else "↑ 上滑"), tr("清空：先清空待选区，没有待选区时删除这一行"), f.clearLit, colors)
    }
}

private const val LOOP_MS = 10_000L
private val KEY_HEIGHT = 34.dp
private val GAP = 4.dp
private val ROW_SPACING = 8.dp

@Composable
private fun Legend(direction: String, text: String, lit: Boolean, colors: AppColors) {
    val glow by androidx.compose.animation.core.animateFloatAsState(if (lit) 0.12f else 0f, label = "legend")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(colors.tint.copy(alpha = glow))
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        androidx.compose.material3.Text(direction, color = colors.tint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.widthIn(min = 44.dp).padding(end = 10.dp))
        androidx.compose.material3.Text(text, color = colors.secondary, fontSize = 13.sp)
    }
}

@Composable
private fun DemoKeyboard(f: DemoFrame, sample: String, swapped: Boolean, colors: AppColors) {
    val board = if (colors.dark) Color(0xFF3A3A3C) else Color(0xFFD1D1D6)
    val utility = if (colors.dark) Color(0xFF636366) else Color(0xFFAEAEB2)
    val key = colors.card
    val accent = colors.tint
    val height = ROW_SPACING + KEY_HEIGHT * 3 + ROW_SPACING * 2 + 10.dp
    BoxWithConstraints(Modifier.fillMaxWidth().height(height)) {
        val width = maxWidth.value
        val inner = width - 8
        val flex = (inner - GAP.value * 2) / 9.8f
        val deleteWidth = flex * 1.4f
        val lastRowTop = ROW_SPACING.value + (KEY_HEIGHT.value + ROW_SPACING.value) * 2
        // The delete key, in dp.
        val kx = 4 + inner - deleteWidth
        val ky = lastRowTop
        val kw = deleteWidth
        val kh = KEY_HEIGHT.value
        Canvas(Modifier.fillMaxSize()) {
            val u = density
            drawRoundRect(board, cornerRadius = CornerRadius(8 * u))
            fun row(count: Int, left: Float, right: Float, top: Float) {
                val w = (right - left - GAP.value * (count - 1)) / count
                for (i in 0 until count) {
                    drawRoundRect(key, Offset((left + i * (w + GAP.value)) * u, top * u), Size(w * u, kh * u), CornerRadius(5 * u))
                }
            }
            val top = ROW_SPACING.value
            row(10, 4f, 4 + inner, top)
            row(9, 18f, 4 + inner - 14, top + kh + ROW_SPACING.value)
            drawRoundRect(utility, Offset(4 * u, ky * u), Size(deleteWidth * u, kh * u), CornerRadius(5 * u))
            row(7, 4 + deleteWidth + GAP.value, kx - GAP.value, ky)
            drawRoundRect(utility, Offset(kx * u, ky * u), Size(kw * u, kh * u), CornerRadius(5 * u))
        }
        if (f.phase != DemoFrame.Phase.None) {
            val steps = f.phase == DemoFrame.Phase.Steps
            val leftward = steps != swapped
            val filled = !steps && f.armed
            val caption = when {
                steps && f.taken == 0 -> tr("左右滑动逐字删除")
                steps -> trFmt("删除 %s", sample.takeLast(f.taken))
                f.armed -> tr("松手清空")
                leftward -> tr("左滑清空")
                else -> tr("上滑清空")
            }
            // The track, in dp: along the row leftward, else up the key's column.
            val rx: Float; val ry: Float; val rw: Float; val rh: Float
            if (leftward) {
                val reach = if (steps) maxOf(0f, -f.fingerX) else 96f
                rx = kx - reach; ry = ky; rw = kw + reach; rh = kh
            } else {
                rh = kh * 2 + 8; rx = kx; ry = ky + kh - rh; rw = kw
            }
            Box(Modifier.alpha(f.trackOpacity.toFloat())) {
                Canvas(Modifier.fillMaxSize()) {
                    val u = density
                    val radius = CornerRadius(minOf(rw, rh) / 2 * u)
                    drawRoundRect(if (filled) accent else utility, Offset(rx * u, ry * u), Size(rw * u, rh * u), radius)
                    drawRoundRect(accent, Offset(rx * u, ry * u), Size(rw * u, rh * u), radius, style = Stroke(1.5f * u))
                }
                val chevron = if (filled) KeyIcon.Eraser else if (leftward) KeyIcon.ChevronLeft else KeyIcon.ChevronUp
                if (!leftward || rw >= kw + 24) {
                    val cx = if (leftward) rx + 16 else rx + rw / 2
                    val cy = if (leftward) ry + rh / 2 else ry + 14
                    Icon(chevron, if (filled) Color.White else accent, 16.dp, Modifier.at(cx, cy, 16f))
                }
                Icon(KeyIcon.Backspace, if (filled) Color.White else colors.text, 18.dp, Modifier.at(kx + kw / 2, ky + kh / 2, 18f))
                // The caption's trailing edge and bottom.
                val trail = if (leftward) rx + rw else rx - 8
                val bottom = if (leftward) ry - 8 else ry + 28
                Box(Modifier.size(trail.dp, bottom.dp), contentAlignment = Alignment.BottomEnd) {
                    Box(
                        Modifier.shadow(3.dp, RoundedCornerShape(50)).clip(RoundedCornerShape(50))
                            .background(if (filled) accent else colors.card).height(26.dp).padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.material3.Text(caption, color = if (filled) Color.White else colors.text,
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        Canvas(Modifier.fillMaxSize().alpha(f.fingerOpacity.toFloat())) {
            val u = density
            val center = Offset((kx + kw / 2 + f.fingerX) * u, (ky + kh / 2 + f.fingerY) * u)
            drawCircle(accent.copy(alpha = 0.35f), 15 * u, center)
            drawCircle(accent, 15 * u, center, style = Stroke(2 * u))
        }
    }
}

/** Centres a [size]-dp square on (x, y) in dp. */
private fun Modifier.at(x: Float, y: Float, size: Float): Modifier =
    offset((x - size / 2).dp, (y - size / 2).dp)

/** Where the demo is at a moment `t` (0..<1) of its loop. */
private class DemoFrame(t: Double, swapped: Boolean) {
    enum class Phase { None, Steps, Clear }
    var phase = Phase.None
    var fingerX = 0f
    var fingerY = 0f
    var fingerOpacity = 0.0
    var trackOpacity = 0.0
    var taken = 0
    var armed = false
    var cleared = false
    var textOpacity = 1.0
    var stepsLit = false
    var clearLit = false

    init {
        val step = 18f
        // Stepwise delete: 0.03–0.34.
        if (t >= 0.03 && t < 0.40) {
            phase = if (t < 0.34) Phase.Steps else Phase.None
            stepsLit = true
            val up = if (swapped) -16f * ramp(t, 0.04, 0.07).toFloat() else 0f
            val start = if (swapped) 0.07 else 0.04
            val x = -lerp(t, listOf(start to 0f, 0.09 to step, 0.14 to step * 2, 0.19 to step * 3, 0.26 to step * 2))
            fingerX = x; fingerY = up
            fingerOpacity = ramp(t, 0.03, 0.04) * (1 - ramp(t, 0.32, 0.34))
            trackOpacity = ramp(t, 0.035, 0.045) * (1 - ramp(t, 0.32, 0.34))
            taken = if (t >= 0.04) ((-x + 0.5f) / step).toInt() else 0
        } else if (t >= 0.40) {
            taken = 2
        }
        // Clearing: 0.42–0.58.
        if (t >= 0.40 && t < 0.60) {
            clearLit = t >= 0.42 && t < 0.58
            phase = if (t >= 0.42 && t < 0.58) Phase.Clear else Phase.None
            val p = ramp(t, 0.42, 0.48).toFloat()
            if (swapped) { fingerX = -96f * p; fingerY = 0f } else { fingerX = 0f; fingerY = -60f * p }
            fingerOpacity = ramp(t, 0.41, 0.42) * (1 - ramp(t, 0.56, 0.58))
            trackOpacity = ramp(t, 0.415, 0.425) * (1 - ramp(t, 0.56, 0.58))
            armed = t >= 0.48
        }
        cleared = t >= 0.56 && t < 0.88
        if (t >= 0.88) {
            taken = 0
            textOpacity = ramp(t, 0.88, 0.92)
        }
    }

    companion object {
        fun ramp(t: Double, a: Double, b: Double): Double = ((t - a) / (b - a)).coerceIn(0.0, 1.0)

        fun lerp(t: Double, keys: List<Pair<Double, Float>>): Float {
            val first = keys.first()
            if (t <= first.first) return first.second
            for ((a, b) in keys.zipWithNext()) {
                if (t <= b.first) return a.second + (b.second - a.second) * ramp(t, a.first, b.first).toFloat()
            }
            return keys.last().second
        }
    }
}
