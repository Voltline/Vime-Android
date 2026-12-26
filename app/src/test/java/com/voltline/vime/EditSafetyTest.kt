package com.voltline.vime

import com.voltline.vime.ime.EditAnchor
import com.voltline.vime.ime.TypingContext
import com.voltline.vime.ime.replaceSuffix
import org.junit.Assert.*
import org.junit.Test

class EditSafetyTest {
    @Test fun wordDeleteStopsAtLineBreakAfterTrailingSpaces() {
        for (lineBreak in listOf("\r", "\n", "\r\n")) {
            assertEquals(2 + lineBreak.length, com.voltline.vime.ime.WordDeletion.length("tea" + lineBreak + "  "))
            assertEquals(lineBreak.length, com.voltline.vime.ime.WordDeletion.length("tea" + lineBreak))
        }
    }

    @Test fun sameWordAtAnotherCaretIsNotTheLastGlide() {
        val last = EditAnchor(TypingContext("tea break tea ", ""), 14)
        assertTrue(last.matches(last, "tea "))
        assertFalse(last.matches(EditAnchor(TypingContext("tea ", "break tea "), 4), "tea "))
        assertFalse(last.matches(last.copy(caret = 4), "tea "))
        assertFalse(last.matches(null, "tea "))
        assertFalse(last.matches(last, "eat "))
    }

    @Test fun failedDeleteNeverAppendsAndFailedReplacementRestoresOriginal() {
        var text = "tea "
        assertFalse(replaceSuffix("tea ", "eat ", { false }, { text += it; true }))
        assertEquals("tea ", text)
        assertFalse(replaceSuffix("tea ", "eat ", { text = text.dropLast(it); true }, {
            if (it == "eat ") false else { text += it; true }
        }))
        assertEquals("tea ", text)
        assertTrue(replaceSuffix("tea ", "eat ", { text = text.dropLast(it); true }, { text += it; true }))
        assertEquals("eat ", text)
    }
}

class SkinNameTest {
    @Test fun copySuffixKeepsSupplementaryCharactersIntact() {
        val name = "a".repeat(57) + "🍵bc"
        val copy = com.voltline.vime.ime.PortableSkin.copyName(name, setOf(name))
        assertEquals("a".repeat(57) + "🍵 2", copy)
        assertEquals(60, copy.codePointCount(0, copy.length))
        assertEquals(copy, copy.toByteArray().decodeToString())
    }
}
