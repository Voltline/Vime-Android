package com.voltline.vime

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.voltline.vime.keyboard.KeyOverlay
import com.voltline.vime.keyboard.KeySpec
import com.voltline.vime.keyboard.LetterSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The emoji key's top 45% types the letter right above (KeyboardTouchSurface.letterAboveEmojiKey). */
class EmojiKeyTopTest {
    private fun top(row: Int) = 4.75f + row * 56f
    private fun rect(x: Float, row: Int, w: Float = 36.8f) = Rect(x, top(row), x + w, top(row) + 46.5f)
    private val emoji = rect(70.7f, 3)

    /** The phone letter rows as the overlay knows them, in the 440 basis. */
    private fun letters(pad: Boolean = false) = KeyOverlay().apply {
        "qwertyuiop".forEachIndexed { i, ch -> letters[ch] = LetterSlot(rect(5f + i * 43.8f, 0), KeySpec(letter = ch, pad = pad)) }
        "asdfghjkl".forEachIndexed { i, ch -> letters[ch] = LetterSlot(rect(27.5f + i * 43.75f, 1), KeySpec(letter = ch, pad = pad)) }
        "zxcvbnm".forEachIndexed { i, ch -> letters[ch] = LetterSlot(rect(70.7f + i * 43.8f, 2), KeySpec(letter = ch, pad = pad)) }
    }

    private fun at(overlay: KeyOverlay, x: Float, share: Float) =
        overlay.letterAboveEmojiKey(emoji, Offset(x, emoji.top + emoji.height * share))?.spec?.letter

    @Test fun topOfTheKeyTypesTheLetterAbove() {
        val overlay = letters()
        assertEquals('z', at(overlay, 80f, 0f))
        assertEquals('z', at(overlay, 100f, 0.3f))
        assertEquals('z', at(overlay, 89f, 0.449f))
        // The lower half of the gap above, which is the emoji key's cell.
        assertEquals('z', at(overlay, 89f, -0.1f))
    }

    @Test fun nearestLetterAboveWinsSideways() {
        val overlay = letters()
        // Past the middle between Z and X the finger is nearer X.
        assertEquals('x', at(overlay, 111.5f, 0.2f))
        assertEquals('z', at(overlay, 110f, 0.2f))
    }

    @Test fun lowerPartStillOpensEmoji() {
        val overlay = letters()
        assertNull(at(overlay, 89f, 0.45f))
        assertNull(at(overlay, 89f, 0.8f))
    }

    @Test fun noLettersAboveKeepsTheKeyWhole() {
        // The number and symbol panels: nothing typed from the top.
        assertNull(at(KeyOverlay(), 89f, 0.1f))
        // The nine-key, kana and 천지인 pads keep their emoji key whole.
        assertNull(at(letters(pad = true), 89f, 0.1f))
    }
}
