package com.voltline.vime.ime

import org.json.JSONArray

/** KeyboardKeyLayout v1. The surrounding 123 and Return keys are fixed. */
internal object KeyboardLayout {
    val standard = listOf("emoji", "punctuation", "space", "language")
    val swipeDefaults = "qwertyuiopasdfghjklzxcvbnm".map { it.toString() }
        .zip("1234567890-/:;()~“”@·#`?!…".map { it.toString() }).toMap()
    val required = setOf("space", "language")

    fun symbol(text: String): Boolean {
        if (text.isEmpty() || text != text.trim() || text.any { it.isISOControl() }) return false
        val breaks = java.text.BreakIterator.getCharacterInstance(java.util.Locale.ROOT)
        breaks.setText(text)
        repeat(4) { if (breaks.next() == java.text.BreakIterator.DONE) return true }
        return breaks.next() == java.text.BreakIterator.DONE
    }

    fun valid(row: List<String>) = row.containsAll(required) && row.distinct().size == row.size &&
        row.count { it.startsWith("symbol:") } <= 2 &&
        row.all { it in standard || (it.startsWith("symbol:") && symbol(it.substringAfter(':'))) }

    fun insert(row: List<String>, key: String): List<String>? {
        val index = if (key == "emoji") 0 else row.indexOf("space")
        if (index < 0) return null
        return row.toMutableList().apply { add(index, key) }.takeIf(::valid)
    }

    fun move(row: List<String>, from: Int, to: Int): List<String> =
        row.toMutableList().apply { add(to, removeAt(from)) }

    fun parse(array: JSONArray): List<String> =
        List(array.length()) { array.get(it) as String }.also { require(valid(it)) }

    fun forField(row: List<String>, address: Boolean): List<String> {
        if (!address) return row
        return row.toMutableList().apply {
            if ("punctuation" !in this) add(indexOf("space"), "punctuation")
            if ("emoji" !in this) add(indexOf("punctuation"), "emoji")
        }
    }
}
