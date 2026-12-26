package com.voltline.vime.ime

/** A bounded snapshot, only for an unselected caret in an ordinary text field. */
internal data class TypingContext(val before: String, val after: String) {
    fun englishWord(): String? {
        fun Char.inWord() = isLetterOrDigit() || this == '\''
        if (after.firstOrNull()?.inWord() == true) return null
        val word = before.takeLastWhile { it.inWord() }
        if (word.length !in 1..48 || word.first() == '\'' || word.none { it.isLetter() }) return null
        return word.takeIf { it.all { c -> c in 'a'..'z' || c in 'A'..'Z' || c == '\'' } }
    }

    fun contractionWord(): String? {
        val word = englishWord() ?: return null
        val previous = before.getOrNull(before.length - word.length - 1)
        return word.takeIf { previous == null || previous.isWhitespace() || previous in "([\"“‘" }
    }

    fun doubleSpace(elapsedMs: Long): Boolean {
        if (elapsedMs !in 0L..<600L || !before.endsWith(' ')) return false
        return before.dropLast(1).lastOrNull { it !in "\"')]}”’»" }?.isLetterOrDigit() == true
    }

    fun replacing(suffix: String, text: String): TypingContext? {
        if (suffix.isEmpty() || !before.endsWith(suffix)) return null
        return copy(before = (before.dropLast(suffix.length) + text).takeLast(LIMIT))
    }

    companion object {
        // The shared arithmetic parser needs the whole 128-character run and its boundary.
        const val LIMIT = 160
        fun sentenceStart(before: String): Boolean {
            val last = before.lastOrNull() ?: return true
            if (!last.isWhitespace()) return false
            if (last == '\n' || last == '\r') return true
            val end = before.lastOrNull { !it.isWhitespace() && it !in "\"'”’)]»」』）" } ?: return true
            return end in ".!?。！？"
        }
    }
}

/** One short-lived edit in a single input session. Some editors omit absolute offsets. */
internal data class EditAnchor(val context: TypingContext, val caret: Int?) {
    fun matches(current: EditAnchor?, suffix: String): Boolean =
        current == this && context.before.endsWith(suffix)
}

/** Do not append a replacement if the editor refused the delete. */
internal inline fun replaceSuffix(
    original: String, replacement: String, delete: (Int) -> Boolean, insert: (String) -> Boolean,
): Boolean {
    if (!delete(original.length)) return false
    if (insert(replacement)) return true
    insert(original)
    return false
}
