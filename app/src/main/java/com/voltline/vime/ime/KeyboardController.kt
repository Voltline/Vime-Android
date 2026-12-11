package com.voltline.vime.ime

import android.content.Context
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.voltline.vime.engine.Edit
import com.voltline.vime.engine.EngineData
import com.voltline.vime.engine.EngineState
import com.voltline.vime.engine.InputLanguage
import com.voltline.vime.engine.KeyboardLayout
import com.voltline.vime.engine.NativeEngine
import java.io.File
import kotlin.concurrent.thread

/** Sends keys to Vime's input session and applies the edits it returns to
 *  the focused field. */
class KeyboardController(private val service: InputMethodService) {
    private val prefs = service.getSharedPreferences("keyboard", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())

    var ready by mutableStateOf(false); private set
    var failed by mutableStateOf(false); private set
    var language by mutableStateOf(InputLanguage.entries[prefs.getInt("language", 0)]); private set
    var layout by mutableStateOf(KeyboardLayout.entries[prefs.getInt("layout", 0)]); private set
    var state by mutableStateOf(EngineState.empty); private set

    val composing: Boolean get() = state.composing

    fun start() {
        thread(name = "vime-engine-data") {
            val resources = runCatching { EngineData.install(service) }.getOrNull()
            // The engine runs on the main thread, as Vime's sessions do on iOS.
            main.post {
                val ok = resources != null && runCatching {
                    NativeEngine.listener = { apply(it) }
                    NativeEngine.start(File(service.filesDir, "vime").path, resources.path,
                        File(service.cacheDir, "vime").path)
                }.getOrDefault(false)
                ready = ok; failed = !ok
                if (ok) { apply(NativeEngine.setMode(language.code, layout.code)); apply(NativeEngine.startInput()) }
            }
        }
    }

    fun type(text: String) = call { NativeEngine.type(text) } ?: commit(text)
    fun literal(text: String) = call { NativeEngine.insertLiteral(text) } ?: commit(text)
    fun select(index: Int) { call { NativeEngine.select(index) } }
    fun chooseSyllable(syllable: String) { call { NativeEngine.chooseSyllable(syllable) } }
    fun backspace() = call { NativeEngine.backspace() } ?: service.sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
    fun space() = call { NativeEngine.space() } ?: commit(" ")
    fun enter() = call { NativeEngine.enter() } ?: performReturn()
    fun kana(key: Int, flick: Int) { call { NativeEngine.kana(key, flick) } }
    fun kanaModifier() { call { NativeEngine.kanaModifier() } }
    fun kanaPunctuation(flick: Int) { call { NativeEngine.kanaPunctuation(flick) } }

    fun switchLanguage() {
        language = if (language == InputLanguage.Chinese) InputLanguage.Japanese else InputLanguage.Chinese
        modeChanged()
    }

    fun switchLayout() {
        layout = if (layout == KeyboardLayout.Qwerty) KeyboardLayout.NineKey else KeyboardLayout.Qwerty
        modeChanged()
    }

    /** A new field, or the keyboard shown again. */
    fun startInput() {
        service.currentInputConnection?.finishComposingText()
        if (ready) apply(NativeEngine.startInput()) else state = EngineState.empty
        updateLeftContext()
    }

    /** The keyboard hides: keep what is composed as typed. */
    fun finishInput() {
        if (ready && composing) apply(NativeEngine.confirm())
        service.currentInputConnection?.finishComposingText()
    }

    private fun modeChanged() {
        prefs.edit().putInt("language", language.ordinal).putInt("layout", layout.ordinal).apply()
        if (ready) apply(NativeEngine.setMode(language.code, layout.code))
    }

    private inline fun call(body: () -> String): Unit? {
        if (!ready) return null
        apply(body())
        return Unit
    }

    private fun commit(text: String) { service.currentInputConnection?.commitText(text, 1) }

    private fun apply(json: String) {
        val next = EngineState.parse(json)
        val connection = service.currentInputConnection
        connection?.beginBatchEdit()
        // Commits replace the marked text; a composition that ends without one is dropped.
        if (state.composing && (next.edits.isNotEmpty() || !next.composing)) connection?.setComposingText("", 1)
        for (edit in next.edits) when (edit) {
            is Edit.Insert -> connection?.commitText(edit.text, 1)
            // A plain backspace goes as a key, so a selection is deleted as
            // the field does it. Deletes in a sequence (a suggestion replacing
            // the word before it) must stay in order with the inserts, which
            // key events, handled after the batch, do not.
            is Edit.Delete -> if (next.edits.size == 1) repeat(edit.count) { service.sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL) }
                else connection?.deleteSurroundingTextInCodePoints(edit.count, 0)
            is Edit.Return -> performReturn()
            is Edit.Move -> repeat(kotlin.math.abs(edit.offset)) {
                service.sendDownUpKeyEvents(if (edit.offset < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT)
            }
        }
        if (next.composing && next.preedit.isNotEmpty()) connection?.setComposingText(next.preedit, 1)
        else if (state.composing || next.edits.isNotEmpty()) connection?.finishComposingText()
        connection?.endBatchEdit()
        state = next
        if (next.edits.isNotEmpty()) updateLeftContext()
    }

    /** The text before the caret, outside the composition, for ranking and
     *  next-word suggestions. */
    private fun updateLeftContext() {
        if (!ready || composing) return
        val before = service.currentInputConnection?.getTextBeforeCursor(64, 0)?.toString() ?: ""
        NativeEngine.setLeftContext(before)
    }

    private fun performReturn() {
        val info = service.currentInputEditorInfo
        val action = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val noAction = (info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
        if (!noAction && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED)
            service.currentInputConnection?.performEditorAction(action)
        else service.sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
    }
}
