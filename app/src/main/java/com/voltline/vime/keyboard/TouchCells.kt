package com.voltline.vime.keyboard

/** A key's touch cell, in points of the 440 basis (KeyboardView.updateTouchBounds). */
class TouchCell(val left: Float, val top: Float, val right: Float, val bottom: Float)

/**
 * iOS splits the whole key area among the keys: every boundary lies at the
 * middle of a gap, never inside a painted key, and keys at the edge reach
 * the edge, so no touch on the keyboard falls between keys. [reserved] are
 * areas drawn apart from the keys (the nine-key and number rails), which
 * keys share gaps with but never cover.
 */
fun touchCells(keys: List<Placed>, width: Float, height: Float, reserved: List<Placed> = emptyList()): Map<Placed, TouchCell> {
    val all = keys + reserved
    val eps = 0.01f
    return keys.associateWith { k ->
        val row = all.filter { it !== k && it.y < k.y + k.h - eps && it.y + it.h > k.y + eps }
        val column = all.filter { it !== k && it.x < k.x + k.w - eps && it.x + it.w > k.x + eps }
        TouchCell(
            left = row.filter { it.x + it.w <= k.x + eps }.maxOfOrNull { (it.x + it.w + k.x) / 2 } ?: 0f,
            top = column.filter { it.y + it.h <= k.y + eps }.maxOfOrNull { (it.y + it.h + k.y) / 2 } ?: 0f,
            right = row.filter { it.x >= k.x + k.w - eps }.minOfOrNull { (k.x + k.w + it.x) / 2 } ?: width,
            bottom = column.filter { it.y >= k.y + k.h - eps }.minOfOrNull { (k.y + k.h + it.y) / 2 } ?: height,
        )
    }
}
