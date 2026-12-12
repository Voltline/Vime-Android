package com.voltline.vime.ime

import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.voltline.vime.engine.GlyphSupport
import com.voltline.vime.engine.NativeEngine
import org.json.JSONObject

/** Short-lived replacements. Never edit a different field, selection or changed suffix. */
internal class TypingAssistance(
    private val service: InputMethodService,
    private val main: Handler,
    private val prefs: KeyboardPrefs,
    private val didReplace: () -> Unit,
) {
    private data class Offer(val anchor: TypingContext, val suffix: String, val choices: List<String>, val word: Boolean)
    private data class Fix(val anchor: TypingContext, val inserted: String, val original: String)

    private var offer by mutableStateOf<Offer?>(null)
    val words get() = offer?.takeIf { it.word }?.choices.orEmpty()
    val calculations get() = offer?.takeUnless { it.word }?.choices.orEmpty()
    private var fix: Fix? = null
    private var kept: TypingContext? = null
    private var spaceAt = -1L
    private var spaceAnchor: TypingContext? = null
    private var pending: Runnable? = null
    private var dismissed: TypingContext? = null

    private fun snapshot() = service.currentInputConnection?.typingContext()

    fun reset() {
        pending?.let { main.removeCallbacks(it) }
        pending = null
        offer = null
        fix = null
        kept = null
        spaceAnchor = null
        dismissed = null
    }

    fun dismiss() {
        dismissed = offer?.anchor
        offer = null
    }

    fun refresh(english: Boolean, numbers: Boolean) {
        pending?.let { main.removeCallbacks(it) }
        pending = null
        if (!english && !numbers) { offer = null; return }
        val query = Runnable {
            val anchor = snapshot()
            if (anchor == null || anchor == dismissed) { offer = null; return@Runnable }
            dismissed = null
            if (offer?.anchor == anchor && offer?.word == english) return@Runnable
            offer = if (numbers) calculation(anchor) else completions(anchor)
        }
        // Coalesce the edit and the editor's following selection callback.
        pending = query
        main.postDelayed(query, if (numbers) 0L else 36L)
    }

    private fun calculation(anchor: TypingContext): Offer? {
        val value = JSONObject(NativeEngine.call("calculation", 0, anchor.before))
        val expression = value.optString("expression").ifEmpty { return null }
        return Offer(anchor, expression, listOf(value.getString("result"), value.getString("equation")), false)
    }

    private fun completions(anchor: TypingContext): Offer? {
        val word = anchor.englishWord() ?: return null
        val result = JSONObject(NativeEngine.call("englishWord", 0, word))
        fun items(name: String): List<String> {
            val array = result.optJSONArray(name) ?: return emptyList()
            return List(array.length()) { array.getString(it) }
        }
        val emoji = items("emoji").map { prefs.emojiTones[it] ?: it }.filter(GlyphSupport::canDisplayCluster)
        val choices = (items("completions") + emoji).distinct().filter { it != word }.take(8)
        return Offer(anchor, word, choices, true)
    }

    fun pick(choice: String) {
        val current = offer ?: return
        if (choice !in current.choices) return
        val text = if (current.word) choice + autoSpace(current.anchor.after.firstOrNull()) else choice
        replace(current.anchor, current.suffix, text)
    }

    fun space(): Boolean {
        val anchor = snapshot() ?: return false
        val now = SystemClock.elapsedRealtime()
        if (prefs.englishDoubleSpacePeriod && spaceAnchor == anchor && anchor.doubleSpace(now - spaceAt)) {
            return replace(anchor, " ", ". ")
        }
        val word = if (prefs.englishContractions && anchor != kept) anchor.contractionWord() else null
        if (word != null) {
            val fixed = NativeEngine.call("contraction", 0, word)
            val inserted = "$fixed "
            val updated = anchor.replacing(word, inserted)
            if (fixed.isNotEmpty() && updated != null && replace(anchor, word, inserted)) {
                fix = Fix(updated, inserted, word)
                spaceAnchor = updated
                spaceAt = now
                return true
            }
        }
        reset()
        spaceAt = now
        spaceAnchor = anchor.copy(before = (anchor.before + " ").takeLast(TypingContext.LIMIT))
        return false
    }

    fun undo(): Boolean {
        val item = fix ?: return false
        if (!replace(item.anchor, item.inserted, item.original)) return false
        kept = snapshot()
        return true
    }

    fun caretChanged() {
        if (fix == null && spaceAnchor == null && kept == null) return
        val anchor = snapshot()
        if (anchor != fix?.anchor) fix = null
        if (anchor != spaceAnchor) spaceAnchor = null
        if (anchor != kept) kept = null
    }

    private fun replace(anchor: TypingContext, suffix: String, text: String): Boolean {
        val connection = service.currentInputConnection ?: return false
        reset()
        connection.beginBatchEdit()
        try {
            if (connection.typingContext() != anchor || !anchor.before.endsWith(suffix)) return false
            if (!connection.deleteSurroundingText(suffix.length, 0)) return false
            if (!connection.commitText(text, 1)) {
                connection.commitText(suffix, 1)
                return false
            }
        } finally {
            connection.endBatchEdit()
        }
        didReplace()
        return true
    }
}
