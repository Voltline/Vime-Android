package com.voltline.vime.keyboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Key and toolbar symbols, drawn so they look the same on every device. */
enum class KeyIcon { ArrowLeft, ArrowUp, ArrowDown, LineStart, LineEnd, WordLeft, WordRight, Paste, Clipboard, ChevronLeft, ChevronRight, Eraser, ArrowRight, Backspace, Shift, ShiftOn, CapsLock, Emoji, ChevronDown, ChevronUp, Close, Return, Left, Right, Up, Down, Undo, Search, Pin, PinOn, Trash,
    Sliders, Speaker, TextBox, Vibration, Cursor, Keyboard, Grid, Globe, UpDown, Check, Copy, Cut, SelectAll, Select, Person, Shield }

@Composable
fun Icon(icon: KeyIcon, color: Color, size: Dp, modifier: Modifier = Modifier) {
    // An offscreen layer so the face's cut-outs show the key through them.
    Canvas(modifier.size(size).graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) { drawIcon(icon, color) }
}

private fun DrawScope.p(x: Float, y: Float) = Offset(x * size.width, y * size.height)

fun DrawScope.drawIcon(icon: KeyIcon, color: Color) {
    val w = size.minDimension
    val stroke = Stroke(width = w * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun path(vararg points: Pair<Float, Float>, close: Boolean = false) = Path().apply {
        points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * size.width, y * size.height) else lineTo(x * size.width, y * size.height) }
        if (close) close()
    }
    when (icon) {
        KeyIcon.Backspace -> {
            drawPath(path(0.08f to 0.5f, 0.32f to 0.22f, 0.92f to 0.22f, 0.92f to 0.78f, 0.32f to 0.78f, close = true), color, style = stroke)
            drawLine(color, p(0.48f, 0.38f), p(0.72f, 0.62f), stroke.width, StrokeCap.Round)
            drawLine(color, p(0.72f, 0.38f), p(0.48f, 0.62f), stroke.width, StrokeCap.Round)
        }
        KeyIcon.Shift, KeyIcon.ShiftOn, KeyIcon.CapsLock -> {
            val arrow = path(0.5f to 0.12f, 0.9f to 0.52f, 0.68f to 0.52f, 0.68f to 0.74f, 0.32f to 0.74f, 0.32f to 0.52f, 0.1f to 0.52f, close = true)
            drawPath(arrow, color, style = if (icon == KeyIcon.Shift) stroke else Fill)
            if (icon != KeyIcon.Shift) drawPath(arrow, color, style = stroke)
            if (icon == KeyIcon.CapsLock) drawLine(color, p(0.32f, 0.88f), p(0.68f, 0.88f), stroke.width, StrokeCap.Round)
        }
        KeyIcon.Emoji -> {
            // face.smiling: an outlined face, as iOS's key shows.
            drawCircle(color, w * 0.4f, center, style = stroke)
            drawCircle(color, w * 0.055f, p(0.38f, 0.4f))
            drawCircle(color, w * 0.055f, p(0.62f, 0.4f))
            drawArc(color, 25f, 130f, false, p(0.31f, 0.32f), Size(w * 0.38f, w * 0.36f), style = stroke)
        }
        KeyIcon.ChevronDown -> drawPath(path(0.22f to 0.38f, 0.5f to 0.64f, 0.78f to 0.38f), color, style = stroke)
        KeyIcon.ChevronUp -> drawPath(path(0.22f to 0.62f, 0.5f to 0.36f, 0.78f to 0.62f), color, style = stroke)
        KeyIcon.Close -> {
            drawLine(color, p(0.28f, 0.28f), p(0.72f, 0.72f), stroke.width, StrokeCap.Round)
            drawLine(color, p(0.72f, 0.28f), p(0.28f, 0.72f), stroke.width, StrokeCap.Round)
        }
        KeyIcon.Return -> drawPath(path(0.82f to 0.24f, 0.82f to 0.62f, 0.2f to 0.62f, 0.36f to 0.46f, 0.2f to 0.62f, 0.36f to 0.78f), color, style = stroke)
        KeyIcon.Left -> drawPath(path(0.62f to 0.22f, 0.34f to 0.5f, 0.62f to 0.78f), color, style = stroke)
        KeyIcon.Right -> drawPath(path(0.38f to 0.22f, 0.66f to 0.5f, 0.38f to 0.78f), color, style = stroke)
        KeyIcon.Up -> drawPath(path(0.22f to 0.62f, 0.5f to 0.34f, 0.78f to 0.62f), color, style = stroke)
        KeyIcon.Down -> drawPath(path(0.22f to 0.38f, 0.5f to 0.66f, 0.78f to 0.38f), color, style = stroke)
        KeyIcon.Undo -> {
            // arrow.uturn.backward: a hook back to the left.
            drawPath(path(0.36f to 0.22f, 0.2f to 0.38f, 0.36f to 0.54f), color, style = stroke)
            drawPath(Path().apply {
                moveTo(0.2f * size.width, 0.38f * size.height)
                lineTo(0.6f * size.width, 0.38f * size.height)
                arcTo(androidx.compose.ui.geometry.Rect(0.41f * size.width, 0.38f * size.height, 0.79f * size.width, 0.76f * size.height), -90f, 180f, false)
                lineTo(0.4f * size.width, 0.76f * size.height)
            }, color, style = stroke)
        }
        KeyIcon.Eraser -> {
            // eraser.fill: a slanted block with its tip marked.
            val body = path(0.18f to 0.62f, 0.52f to 0.24f, 0.84f to 0.5f, 0.5f to 0.86f, 0.32f to 0.86f, close = true)
            drawPath(body, color)
            drawLine(Color.Black, p(0.34f, 0.44f), p(0.64f, 0.72f), stroke.width, StrokeCap.Round, blendMode = BlendMode.Clear)
        }
        KeyIcon.ArrowLeft -> {
            drawLine(color, p(0.2f, 0.5f), p(0.82f, 0.5f), stroke.width, StrokeCap.Round)
            drawPath(path(0.42f to 0.28f, 0.2f to 0.5f, 0.42f to 0.72f), color, style = stroke)
        }
        KeyIcon.ArrowUp -> {
            drawLine(color, p(0.5f, 0.2f), p(0.5f, 0.82f), stroke.width, StrokeCap.Round)
            drawPath(path(0.28f to 0.42f, 0.5f to 0.2f, 0.72f to 0.42f), color, style = stroke)
        }
        KeyIcon.ArrowDown -> {
            drawLine(color, p(0.5f, 0.18f), p(0.5f, 0.8f), stroke.width, StrokeCap.Round)
            drawPath(path(0.28f to 0.58f, 0.5f to 0.8f, 0.72f to 0.58f), color, style = stroke)
        }
        KeyIcon.LineStart -> {
            // arrow.left.to.line
            drawLine(color, p(0.16f, 0.22f), p(0.16f, 0.78f), stroke.width, StrokeCap.Round)
            drawLine(color, p(0.32f, 0.5f), p(0.86f, 0.5f), stroke.width, StrokeCap.Round)
            drawPath(path(0.52f to 0.3f, 0.32f to 0.5f, 0.52f to 0.7f), color, style = stroke)
        }
        KeyIcon.LineEnd -> {
            drawLine(color, p(0.84f, 0.22f), p(0.84f, 0.78f), stroke.width, StrokeCap.Round)
            drawLine(color, p(0.14f, 0.5f), p(0.68f, 0.5f), stroke.width, StrokeCap.Round)
            drawPath(path(0.48f to 0.3f, 0.68f to 0.5f, 0.48f to 0.7f), color, style = stroke)
        }
        KeyIcon.WordLeft, KeyIcon.WordRight -> {
            // arrow.left.circle / arrow.right.circle
            drawCircle(color, w * 0.38f, center, style = stroke)
            val left = icon == KeyIcon.WordLeft
            drawLine(color, p(0.3f, 0.5f), p(0.7f, 0.5f), stroke.width, StrokeCap.Round)
            if (left) drawPath(path(0.46f to 0.34f, 0.3f to 0.5f, 0.46f to 0.66f), color, style = stroke)
            else drawPath(path(0.54f to 0.34f, 0.7f to 0.5f, 0.54f to 0.66f), color, style = stroke)
        }
        KeyIcon.Paste, KeyIcon.Clipboard -> {
            // clipboard / doc.on.clipboard: a board with its clip on top.
            drawRoundRect(color, p(0.22f, 0.18f), Size(w * 0.56f, w * 0.68f), androidx.compose.ui.geometry.CornerRadius(w * 0.08f), style = stroke)
            drawRoundRect(color, p(0.36f, 0.1f), Size(w * 0.28f, w * 0.14f), androidx.compose.ui.geometry.CornerRadius(w * 0.05f))
            if (icon == KeyIcon.Paste) {
                drawLine(color, p(0.36f, 0.46f), p(0.64f, 0.46f), stroke.width * 0.8f, StrokeCap.Round)
                drawLine(color, p(0.36f, 0.62f), p(0.58f, 0.62f), stroke.width * 0.8f, StrokeCap.Round)
            }
        }
        KeyIcon.Copy -> {
            // doc.on.doc: one page over another.
            drawRoundRect(color, p(0.3f, 0.3f), Size(w * 0.46f, w * 0.54f), androidx.compose.ui.geometry.CornerRadius(w * 0.07f), style = stroke)
            drawPath(path(0.2f to 0.66f, 0.2f to 0.2f, 0.58f to 0.2f), color, style = stroke)
        }
        KeyIcon.Cut -> {
            // scissors: two handles, blades crossing above them.
            drawCircle(color, w * 0.11f, p(0.3f, 0.74f), style = stroke)
            drawCircle(color, w * 0.11f, p(0.7f, 0.74f), style = stroke)
            drawLine(color, p(0.37f, 0.65f), p(0.68f, 0.14f), stroke.width, StrokeCap.Round)
            drawLine(color, p(0.63f, 0.65f), p(0.32f, 0.14f), stroke.width, StrokeCap.Round)
        }
        KeyIcon.SelectAll -> {
            // selection corners around lines of text.
            for ((x, y, dx, dy) in listOf(floatArrayOf(0.16f, 0.2f, 1f, 1f), floatArrayOf(0.84f, 0.2f, -1f, 1f),
                    floatArrayOf(0.16f, 0.8f, 1f, -1f), floatArrayOf(0.84f, 0.8f, -1f, -1f))) {
                drawPath(path(x to y + dy * 0.16f, x to y, x + dx * 0.16f to y), color, style = stroke)
            }
            drawLine(color, p(0.34f, 0.42f), p(0.66f, 0.42f), stroke.width * 0.8f, StrokeCap.Round)
            drawLine(color, p(0.34f, 0.58f), p(0.58f, 0.58f), stroke.width * 0.8f, StrokeCap.Round)
        }
        KeyIcon.Select -> {
            // a highlighted run between two selection handles.
            drawRect(color.copy(alpha = color.alpha * 0.3f), p(0.26f, 0.36f), Size(w * 0.48f, w * 0.28f))
            drawLine(color, p(0.22f, 0.3f), p(0.22f, 0.7f), stroke.width, StrokeCap.Round)
            drawLine(color, p(0.78f, 0.3f), p(0.78f, 0.7f), stroke.width, StrokeCap.Round)
            drawCircle(color, w * 0.07f, p(0.22f, 0.22f))
            drawCircle(color, w * 0.07f, p(0.78f, 0.78f))
        }
        KeyIcon.ChevronLeft -> drawPath(path(0.6f to 0.22f, 0.34f to 0.5f, 0.6f to 0.78f), color, style = stroke)
        KeyIcon.ChevronRight -> drawPath(path(0.4f to 0.22f, 0.66f to 0.5f, 0.4f to 0.78f), color, style = stroke)
        KeyIcon.ArrowRight -> {
            drawLine(color, p(0.18f, 0.5f), p(0.8f, 0.5f), stroke.width, StrokeCap.Round)
            drawPath(path(0.58f to 0.28f, 0.8f to 0.5f, 0.58f to 0.72f), color, style = stroke)
        }
        KeyIcon.Search -> {
            drawCircle(color, w * 0.24f, p(0.44f, 0.44f), style = stroke)
            drawLine(color, p(0.62f, 0.62f), p(0.82f, 0.82f), stroke.width, StrokeCap.Round)
        }
        KeyIcon.Pin, KeyIcon.PinOn -> {
            val head = path(0.36f to 0.16f, 0.64f to 0.16f, 0.6f to 0.46f, 0.74f to 0.6f, 0.26f to 0.6f, 0.4f to 0.46f, close = true)
            drawPath(head, color, style = if (icon == KeyIcon.PinOn) Fill else stroke)
            drawPath(head, color, style = stroke)
            drawLine(color, p(0.5f, 0.6f), p(0.5f, 0.86f), stroke.width, StrokeCap.Round)
        }
        KeyIcon.Sliders -> {
            // slider.horizontal.3
            for ((y, knob) in listOf(0.26f to 0.66f, 0.5f to 0.34f, 0.74f to 0.56f)) {
                drawLine(color, p(0.14f, y), p(0.86f, y), stroke.width, StrokeCap.Round)
                drawCircle(color, w * 0.075f, p(knob, y))
            }
        }
        KeyIcon.Speaker -> {
            // speaker.wave.2
            drawPath(path(0.12f to 0.4f, 0.26f to 0.4f, 0.44f to 0.22f, 0.44f to 0.78f, 0.26f to 0.6f, 0.12f to 0.6f, close = true), color)
            drawArc(color, -45f, 90f, false, p(0.42f, 0.36f), Size(w * 0.18f, w * 0.28f), style = stroke)
            drawArc(color, -50f, 100f, false, p(0.44f, 0.22f), Size(w * 0.36f, w * 0.56f), style = stroke)
        }
        KeyIcon.TextBox -> {
            // character.textbox
            drawRoundRect(color, p(0.12f, 0.2f), Size(w * 0.76f, w * 0.6f), androidx.compose.ui.geometry.CornerRadius(w * 0.1f), style = stroke)
            drawPath(path(0.34f to 0.66f, 0.5f to 0.32f, 0.66f to 0.66f), color, style = stroke)
            drawLine(color, p(0.4f, 0.54f), p(0.6f, 0.54f), stroke.width, StrokeCap.Round)
        }
        KeyIcon.Vibration -> {
            // iphone.radiowaves.left.and.right
            drawRoundRect(color, p(0.36f, 0.16f), Size(w * 0.28f, w * 0.68f), androidx.compose.ui.geometry.CornerRadius(w * 0.06f), style = stroke)
            drawArc(color, 120f, 120f, false, p(0.16f, 0.34f), Size(w * 0.16f, w * 0.32f), style = stroke)
            drawArc(color, -60f, 120f, false, p(0.68f, 0.34f), Size(w * 0.16f, w * 0.32f), style = stroke)
        }
        KeyIcon.Cursor -> {
            // character.cursor.ibeam
            drawPath(path(0.16f to 0.74f, 0.32f to 0.3f, 0.48f to 0.74f), color, style = stroke)
            drawLine(color, p(0.22f, 0.58f), p(0.42f, 0.58f), stroke.width, StrokeCap.Round)
            drawLine(color, p(0.7f, 0.2f), p(0.7f, 0.82f), stroke.width, StrokeCap.Round)
            drawLine(color, p(0.62f, 0.2f), p(0.78f, 0.2f), stroke.width, StrokeCap.Round)
            drawLine(color, p(0.62f, 0.82f), p(0.78f, 0.82f), stroke.width, StrokeCap.Round)
        }
        KeyIcon.Keyboard -> {
            drawRoundRect(color, p(0.1f, 0.24f), Size(w * 0.8f, w * 0.52f), androidx.compose.ui.geometry.CornerRadius(w * 0.08f), style = stroke)
            for (row in 0..1) for (col in 0..4) drawCircle(color, w * 0.03f, p(0.24f + col * 0.13f, 0.38f + row * 0.12f))
            drawLine(color, p(0.32f, 0.63f), p(0.68f, 0.63f), stroke.width, StrokeCap.Round)
        }
        KeyIcon.Grid -> {
            // square.grid.2x2
            for (row in 0..1) for (col in 0..1) drawRoundRect(color, p(0.16f + col * 0.38f, 0.16f + row * 0.38f), Size(w * 0.3f, w * 0.3f),
                androidx.compose.ui.geometry.CornerRadius(w * 0.06f), style = stroke)
        }
        KeyIcon.Globe -> {
            drawCircle(color, w * 0.36f, center, style = stroke)
            drawOval(color, p(0.34f, 0.14f), Size(w * 0.32f, w * 0.72f), style = stroke)
            drawLine(color, p(0.14f, 0.5f), p(0.86f, 0.5f), stroke.width, StrokeCap.Round)
        }
        KeyIcon.Person -> {
            drawCircle(color, w * 0.16f, p(0.5f, 0.31f), style = stroke)
            drawPath(Path().apply {
                moveTo(0.2f * size.width, 0.84f * size.height)
                cubicTo(0.2f * size.width, 0.5f * size.height, 0.8f * size.width, 0.5f * size.height, 0.8f * size.width, 0.84f * size.height)
                close()
            }, color, style = stroke)
        }
        KeyIcon.Shield -> {
            drawPath(Path().apply {
                moveTo(0.5f * size.width, 0.12f * size.height)
                lineTo(0.82f * size.width, 0.24f * size.height)
                lineTo(0.82f * size.width, 0.48f * size.height)
                cubicTo(0.82f * size.width, 0.68f * size.height, 0.68f * size.width, 0.82f * size.height, 0.5f * size.width, 0.89f * size.height)
                cubicTo(0.32f * size.width, 0.82f * size.height, 0.18f * size.width, 0.68f * size.height, 0.18f * size.width, 0.48f * size.height)
                lineTo(0.18f * size.width, 0.24f * size.height)
                close()
            }, color, style = stroke)
            drawPath(path(0.36f to 0.5f, 0.47f to 0.61f, 0.65f to 0.4f), color, style = stroke)
        }
        KeyIcon.Check -> drawPath(path(0.2f to 0.52f, 0.42f to 0.74f, 0.82f to 0.28f), color, style = stroke)
        KeyIcon.UpDown -> {
            // chevron.up.chevron.down
            drawPath(path(0.3f to 0.4f, 0.5f to 0.2f, 0.7f to 0.4f), color, style = stroke)
            drawPath(path(0.3f to 0.6f, 0.5f to 0.8f, 0.7f to 0.6f), color, style = stroke)
        }
        KeyIcon.Trash -> {
            drawPath(path(0.26f to 0.3f, 0.32f to 0.84f, 0.68f to 0.84f, 0.74f to 0.3f), color, style = stroke)
            drawLine(color, p(0.18f, 0.3f), p(0.82f, 0.3f), stroke.width, StrokeCap.Round)
            drawLine(color, p(0.4f, 0.16f), p(0.6f, 0.16f), stroke.width, StrokeCap.Round)
        }
    }
}

/** VimeLogo.swift: a V with a short bar after it. */
@Composable
fun VimeLogo(color: Color, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val stroke = Stroke(width = 0.105f * this.size.width, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val v = Path().apply {
            moveTo(0.25f * this@Canvas.size.width, 0.35f * this@Canvas.size.height)
            lineTo(0.46f * this@Canvas.size.width, 0.69f * this@Canvas.size.height)
            lineTo(0.75f * this@Canvas.size.width, 0.28f * this@Canvas.size.height)
        }
        drawPath(v, color, style = stroke)
        drawLine(color, p(0.65f, 0.69f), p(0.77f, 0.69f), stroke.width, StrokeCap.Round)
    }
}

/** 设置图标 on: a small gear (Docs/logo.svg's eight rounded teeth, #2474f5)
 *  over the top-right of the toolbar's round V button, at its 45° point,
 *  ringed in the board colour. The V itself stays as it is. */
@Composable
fun BrandGearBadge(button: Dp, board: Color, modifier: Modifier = Modifier) {
    val diameter = button * 0.38f
    Canvas(modifier.size(button)) {
        val r = size.minDimension / 2
        val center = Offset(r + r * 0.7071f, r - r * 0.7071f)
        val gear = diameter.toPx() / 2
        drawCircle(board, gear + 1.5.dp.toPx(), center)
        val teeth = Path()
        val steps = 96
        for (i in 0..steps) {
            val a = i * 2 * Math.PI / steps
            // Eight teeth, rounded: a raised cosine between the root and the tip.
            val phase = Math.cos(a * 8)
            val radius = gear * (0.8f + 0.2f * (((phase + 1) / 2).let { Math.pow(it, 0.6) }).toFloat())
            val x = center.x + radius * Math.cos(a).toFloat()
            val y = center.y + radius * Math.sin(a).toFloat()
            if (i == 0) teeth.moveTo(x, y) else teeth.lineTo(x, y)
        }
        teeth.close()
        drawPath(teeth, Color(0xFF2474F5))
        drawCircle(board, gear * 0.34f, center)
    }
}
