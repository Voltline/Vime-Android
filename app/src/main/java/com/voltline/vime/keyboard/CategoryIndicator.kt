package com.voltline.vime.keyboard

/** Interpolate the measured left edge and width, including during a reverse drag. */
internal fun categoryIndicator(frames: List<Pair<Float, Float>>, progress: Float): Pair<Float, Float>? {
    if (frames.isEmpty()) return null
    val position = progress.coerceIn(0f, frames.lastIndex.toFloat())
    val lower = position.toInt()
    val (x, width) = frames[lower]
    val (nextX, nextWidth) = frames[(lower + 1).coerceAtMost(frames.lastIndex)]
    val fraction = position - lower
    return (x + (nextX - x) * fraction) to (width + (nextWidth - width) * fraction)
}
