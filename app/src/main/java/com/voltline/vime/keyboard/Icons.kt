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

/** Key and toolbar symbols, drawn so they look the same on every device. */
enum class KeyIcon { Eraser, ArrowRight, Backspace, Shift, ShiftOn, CapsLock, Emoji, ChevronDown, ChevronUp, Close, Return, Left, Right, Up, Down, Undo, Search, Pin, PinOn, Trash }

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
            // A filled face with its features cut out, as iOS's key shows.
            drawCircle(color, w * 0.4f, center)
            drawCircle(Color.Black, w * 0.055f, p(0.38f, 0.4f), blendMode = BlendMode.Clear)
            drawCircle(Color.Black, w * 0.055f, p(0.62f, 0.4f), blendMode = BlendMode.Clear)
            drawArc(Color.Black, 25f, 130f, false, p(0.31f, 0.32f), Size(w * 0.38f, w * 0.36f), style = stroke, blendMode = BlendMode.Clear)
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
