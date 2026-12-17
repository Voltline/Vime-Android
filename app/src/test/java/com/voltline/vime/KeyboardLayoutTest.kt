package com.voltline.vime

import com.voltline.vime.ime.KeyboardLayout
import org.junit.Assert.*
import org.junit.Test

class KeyboardLayoutTest {
    @Test fun optionalKeysReturnToTheirDefaultSlots() {
        val required = listOf("space", "language")
        val punctuation = KeyboardLayout.insert(required, "punctuation")!!
        assertEquals(KeyboardLayout.standard, KeyboardLayout.insert(punctuation, "emoji"))
        assertNull(KeyboardLayout.insert(punctuation, "punctuation"))
        assertFalse(KeyboardLayout.valid(required - "space"))
        assertFalse(KeyboardLayout.valid(required - "language"))
    }

    @Test fun symbolsGoBeforeSpaceEvenAfterMovingIt() {
        val row = KeyboardLayout.move(KeyboardLayout.standard, 2, 0)
        val next = KeyboardLayout.insert(row, "symbol:.com")!!
        assertEquals(listOf("symbol:.com", "space", "emoji", "punctuation", "language"), next)
        assertNull(KeyboardLayout.insert(next, "symbol:.com"))
        assertNull(KeyboardLayout.insert(next, "symbol:"))
        assertNull(KeyboardLayout.insert(next, "symbol:12345"))
        val full = KeyboardLayout.insert(next, "symbol:@")!!
        assertNull(KeyboardLayout.insert(full, "symbol:#"))
        assertEquals(KeyboardLayout.standard, KeyboardLayout.move(row, 0, 2))
    }
}
