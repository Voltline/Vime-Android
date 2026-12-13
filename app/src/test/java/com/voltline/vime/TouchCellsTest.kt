package com.voltline.vime

import com.voltline.vime.keyboard.KeySpec
import com.voltline.vime.keyboard.Metrics
import com.voltline.vime.keyboard.Placed
import com.voltline.vime.keyboard.TouchCell
import com.voltline.vime.keyboard.touchCells
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The plane is split among its keys as KeyboardView.updateTouchBounds does. */
class TouchCellsTest {
    private val width = 440f
    private val height = Metrics.PLANE_HEIGHT
    private fun top(row: Int) = 4.75f + row * 56f
    private fun key(x: Float, y: Float, w: Float, h: Float = 46.5f) = Placed(x, y, w, h, KeySpec())

    /** The phone letter rows: staggered letters, shift and ⌫, the bottom row. */
    private fun qwerty(): List<Placed> = buildList {
        for (i in 0 until 10) add(key(Metrics.letterX(i), top(0), Metrics.LETTER_WIDTH))
        for (i in 0 until 9) add(key(Metrics.letterX(i) + 21.9f, top(1), Metrics.LETTER_WIDTH))
        add(key(5f, top(2), 49.6f))
        for (i in 0 until 7) add(key(Metrics.letterX(i + 1) + 21.9f, top(2), Metrics.LETTER_WIDTH))
        add(key(385.4f, top(2), 49.6f))
        var x = 5f
        for (w in listOf(59.8f, 36.8f, 36.8f, 155f, 41.2f, 70.7f)) { add(key(x, top(3), w)); x += w + 6.6f }
    }

    /** Chinese nine-key: 3×3 pad, right column, bottom row; the rail on the left. */
    private val rail = listOf(key(Metrics.gridX[0], top(0), Metrics.gridW[0], 2 * 56f + 46.5f))
    private fun nineKey(): List<Placed> = buildList {
        for (i in 0 until 9) add(key(Metrics.gridX[i % 3 + 1], top(i / 3), Metrics.gridW[1]))
        for (row in 0 until 3) add(key(Metrics.gridX[4], top(row), Metrics.gridW[4]))
        for (column in 0 until 5) add(key(Metrics.gridX[column], top(3), Metrics.gridW[column]))
    }

    /** Kana pad: its 確定 spans the last two rows of the right column. */
    private fun kana(): List<Placed> = buildList {
        for (row in 0 until 4) add(key(Metrics.gridX[0], top(row), Metrics.gridW[0]))
        for (i in 0 until 12) add(key(Metrics.gridX[i % 3 + 1], top(i / 3), Metrics.gridW[1]))
        add(key(Metrics.gridX[4], top(0), Metrics.gridW[4]))
        add(key(Metrics.gridX[4], top(1), Metrics.gridW[4]))
        add(key(Metrics.gridX[4], top(2), Metrics.gridW[4], 56f + 46.5f))
    }

    private fun TouchCell.contains(x: Float, y: Float) = x >= left && x < right && y >= top && y < bottom
    private fun Placed.contains(x: Float, y: Float) = x >= this.x && x < this.x + w && y >= this.y && y < this.y + h

    private fun check(keys: List<Placed>, reserved: List<Placed> = emptyList()) {
        val cells = touchCells(keys, width, height, reserved)
        // The rails draw themselves; the margin beside one is theirs, not a key's.
        val railCells = touchCells(reserved, width, height, keys).values
        for (k in keys) {
            val c = cells.getValue(k)
            assertTrue("body inside its cell", c.left <= k.x && c.top <= k.y && c.right >= k.x + k.w && c.bottom >= k.y + k.h)
        }
        var y = 0.25f
        while (y < height) {
            var x = 0.25f
            while (x < width) {
                val owners = keys.filter { cells.getValue(it).contains(x, y) }
                val onReserved = railCells.any { it.contains(x, y) }
                if (reserved.any { it.contains(x, y) }) assertTrue("no cell over a rail at ($x,$y)", owners.isEmpty())
                if (onReserved) { x += 0.5f; continue }
                else assertEquals("exactly one cell at ($x,$y)", 1, owners.size)
                owners.singleOrNull()?.let { owner ->
                    keys.firstOrNull { it.contains(x, y) }?.let { body -> assertTrue("a body belongs to its own key at ($x,$y)", body === owner) }
                }
                x += 0.5f
            }
            y += 0.5f
        }
    }

    @Test fun qwertyTilesThePlane() = check(qwerty())
    @Test fun nineKeyTilesAroundItsRail() = check(nineKey(), rail)
    @Test fun kanaTilesWithATallReturnKey() = check(kana())

    @Test fun gapsSplitAtTheirMiddle() {
        val keys = nineKey()
        val cells = touchCells(keys, width, height, rail)
        val five = keys[4]; val six = keys[5]
        val middle = (five.x + five.w + six.x) / 2
        assertEquals(middle, cells.getValue(five).right, 0.001f)
        assertEquals(middle, cells.getValue(six).left, 0.001f)
        // Next to the rail the pad's cell stops in the gap; the bottom row's 123 reaches the edge.
        assertEquals((rail[0].x + rail[0].w + keys[0].x) / 2, cells.getValue(keys[0]).left, 0.001f)
        assertEquals(0f, cells.getValue(keys[12]).left, 0.001f)
    }
}
