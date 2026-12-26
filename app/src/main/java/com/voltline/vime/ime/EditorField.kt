package com.voltline.vime.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection

internal data class EditorField(private val type: Int, private val options: Int = 0) {
    constructor(info: EditorInfo?) : this(info?.inputType ?: InputType.TYPE_NULL, info?.imeOptions ?: 0)
    private val kind = type and InputType.TYPE_MASK_CLASS
    private val variation = type and InputType.TYPE_MASK_VARIATION
    val phone = kind == InputType.TYPE_CLASS_PHONE
    val numeric = kind == InputType.TYPE_CLASS_NUMBER || kind == InputType.TYPE_CLASS_PHONE ||
        kind == InputType.TYPE_CLASS_DATETIME
    val password = when (kind) {
        InputType.TYPE_CLASS_TEXT -> variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
        InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        else -> false
    }
    val email = kind == InputType.TYPE_CLASS_TEXT && (variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
        variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS)
    val address = email || (kind == InputType.TYPE_CLASS_TEXT && variation == InputType.TYPE_TEXT_VARIATION_URI)
    val privateInput = password || options and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0
    val assists = kind == InputType.TYPE_CLASS_TEXT && !privateInput && !address &&
        type and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS == 0

    fun capitalize(before: String): Boolean = when {
        type and InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS != 0 -> true
        type and InputType.TYPE_TEXT_FLAG_CAP_WORDS != 0 -> before.lastOrNull()?.isWhitespace() ?: true
        else -> TypingContext.sentenceStart(before)
    }
}

internal fun InputConnection.typingContext(): TypingContext? {
    if (android.os.Build.VERSION.SDK_INT >= 31) return editAnchor()?.context
    return legacyContext()
}

private fun InputConnection.legacyContext(): TypingContext? {
    if (!getSelectedText(0).isNullOrEmpty()) return null
    val before = getTextBeforeCursor(TypingContext.LIMIT, 0) ?: return null
    val after = getTextAfterCursor(16, 0) ?: return null
    return TypingContext(before.toString(), after.toString())
}

internal fun InputConnection.editAnchor(): EditAnchor? {
    if (android.os.Build.VERSION.SDK_INT >= 31) {
        val sample = getSurroundingText(TypingContext.LIMIT, 16, 0) ?: return null
        val i = sample.selectionStart
        if (i != sample.selectionEnd || i !in 0..sample.text.length) return null
        return EditAnchor(TypingContext(sample.text.substring(0, i), sample.text.substring(i)),
            sample.offset.takeIf { it >= 0 }?.plus(i))
    }
    val context = legacyContext() ?: return null
    val selection = getExtractedText(android.view.inputmethod.ExtractedTextRequest().apply {
        hintMaxChars = 1
    }, 0)
    val caret = selection?.takeIf { it.selectionStart >= 0 && it.selectionStart == it.selectionEnd }
        ?.let { it.startOffset + it.selectionEnd }
    return EditAnchor(context, caret)
}
