package com.voltline.vime.ime

/** Track only marks inserted together by this keyboard in the current field. */
internal class SymbolPairs {
    private data class PairContext(val tail: String, val closing: String)
    private val stack = ArrayDeque<PairContext>()
    val active get() = stack.isNotEmpty()
    fun clear() = stack.clear()

    fun remember(before: String, opening: String) {
        val closing = closingFor(opening) ?: return
        if (stack.size == 16) stack.removeFirst()
        stack.addLast(PairContext((before + opening).takeLast(8), closing))
    }

    fun matches(context: TypingContext, closing: String? = null): Boolean {
        while (stack.isNotEmpty() && stack.last().tail !in context.before) stack.removeLast()
        val pair = stack.lastOrNull() ?: return false
        return context.after.startsWith(pair.closing) &&
            if (closing == null) context.before.endsWith(pair.tail) else closing == pair.closing
    }

    fun pop() { stack.removeLastOrNull() }

    companion object {
        private val pairs = listOf("()", "（）", "[]", "［］", "{}", "｛｝", "“”", "‘’", "「」", "『』",
            "【】", "〔〕", "〈〉", "《》", "〖〗", "〘〙", "〚〛", "⌈⌉", "⌊⌋", "⟨⟩").associate { it[0] to it[1] }
        fun closingFor(text: String) = text.singleOrNull()?.let { pairs[it]?.toString() }
    }
}
