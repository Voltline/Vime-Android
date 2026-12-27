package com.voltline.vime

import com.voltline.vime.app.replaceEdited
import com.voltline.vime.ime.EditAnchor
import com.voltline.vime.ime.TypingContext
import com.voltline.vime.ime.replaceSuffix
import org.junit.Assert.*
import org.junit.Test

class EditSafetyTest {
    @Test fun dictionaryEditRefusesAnEntryChangedElsewhere() {
        data class Entry(val id: String, val text: String)
        val opened = Entry("a", "茶")
        val list = mutableListOf(opened, Entry("b", "水"))
        list.replaceEdited(opened, Entry("a", "茶杯")) { it.id }
        assertEquals("茶杯", list[0].text)
        // Changed or removed since the editor opened: refused, nothing written.
        val changed = mutableListOf(Entry("a", "茶叶"))
        assertThrows(IllegalStateException::class.java) { changed.replaceEdited(opened, Entry("a", "茶杯")) { it.id } }
        assertEquals("茶叶", changed[0].text)
        assertThrows(IllegalStateException::class.java) { mutableListOf<Entry>().replaceEdited(opened, Entry("a", "茶杯")) { it.id } }
        // A new entry is simply added.
        val fresh = mutableListOf<Entry>().apply { replaceEdited(null, Entry("c", "咖啡")) { it.id } }
        assertEquals(listOf(Entry("c", "咖啡")), fresh)
    }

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
