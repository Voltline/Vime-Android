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
import com.voltline.vime.engine.EngineData
import com.voltline.vime.engine.EngineState
import com.voltline.vime.engine.InputLanguage
import com.voltline.vime.engine.KeyboardLayout
import com.voltline.vime.engine.NativeEngine
import kotlin.concurrent.thread

/** Turns key presses into engine calls and edits of the focused field. */
class KeyboardController(private val service: InputMethodService) {
    private val prefs = service.getSharedPreferences("keyboard", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())

    var ready by mutableStateOf(false); private set
    var failed by mutableStateOf(false); private set
    var language by mutableStateOf(InputLanguage.entries[prefs.getInt("language", 0)]); private set
    var layout by mutableStateOf(KeyboardLayout.entries[prefs.getInt("layout", 0)]); private set
    var state by mutableStateOf(EngineState.empty); private set

    val composing: Boolean get() = state.composing.isNotEmpty()

    fun start() {
        thread(name = "vime-engine-start") {
            val ok = runCatching { NativeEngine.start(EngineData.install(service).path) }.getOrDefault(false)
            main.post {
                ready = ok; failed = !ok
                if (ok) NativeEngine.setMode(language.code, layout.code)
            }
        }
    }

    fun type(key: String) {
        if (!ready) { commit(key); return }
        apply(NativeEngine.type(key))
    }

    fun select(index: Int) { if (ready) apply(NativeEngine.select(index)) }

    fun backspace() {
        if (ready && composing) apply(NativeEngine.backspace())
        else service.sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
    }

    fun space() {
        if (composing && state.candidates.isNotEmpty()) select(0)
        else commit(if (language == InputLanguage.Japanese) "　" else " ")
    }

    fun enter() {
        if (composing) { apply(NativeEngine.commitComposition()); return }
        val info = service.currentInputEditorInfo
        val action = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val noAction = (info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
        if (!noAction && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED)
            service.currentInputConnection?.performEditorAction(action)
        else service.sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
    }

    /** Punctuation: takes the first candidate of what is composed, then the mark. */
    fun punctuation(mark: String) {
        if (composing && state.candidates.isNotEmpty()) select(0)
        if (composing) apply(NativeEngine.commitComposition())
        commit(mark)
    }

    /** Japanese twelve keys: ゛゜小 cycles the last kana typed. */
    fun cycleKanaMark() {
        val last = state.composing.lastOrNull() ?: return
        val next = KanaMarks.next(last) ?: return
        apply(NativeEngine.backspace())
        apply(NativeEngine.type(next.toString()))
    }

    fun switchLanguage() {
        language = if (language == InputLanguage.Chinese) InputLanguage.Japanese else InputLanguage.Chinese
        modeChanged()
    }

    fun switchLayout() {
        layout = if (layout == KeyboardLayout.Qwerty) KeyboardLayout.NineKey else KeyboardLayout.Qwerty
        modeChanged()
    }

    fun reset() {
        if (ready) NativeEngine.clear()
        state = EngineState.empty
        service.currentInputConnection?.finishComposingText()
    }

    private fun modeChanged() {
        if (composing) apply(NativeEngine.commitComposition())
        prefs.edit().putInt("language", language.ordinal).putInt("layout", layout.ordinal).apply()
        if (ready) NativeEngine.setMode(language.code, layout.code)
        state = EngineState.empty
    }

    private fun commit(text: String) { service.currentInputConnection?.commitText(text, 1) }

    private fun apply(json: String) {
        val next = EngineState.parse(json)
        val connection = service.currentInputConnection
        connection?.beginBatchEdit()
        if (next.commit.isNotEmpty()) connection?.commitText(next.commit, 1)
        if (next.composing.isNotEmpty()) connection?.setComposingText(next.composing, 1)
        else if (next.commit.isEmpty()) { connection?.setComposingText("", 1); connection?.finishComposingText() }
        connection?.endBatchEdit()
        state = next
    }
}

/** ゛゜小 on the kana pad: か→が, は→ば→ぱ, つ→っ→づ, あ→ぁ, and back. */
object KanaMarks {
    private val cycles = listOf(
        "かが", "きぎ", "くぐ", "けげ", "こご", "さざ", "しじ", "すず", "せぜ", "そぞ",
        "ただ", "ちぢ", "つっづ", "てで", "とど", "はばぱ", "ひびぴ", "ふぶぷ", "へべぺ", "ほぼぽ",
        "あぁ", "いぃ", "うぅゔ", "えぇ", "おぉ", "やゃ", "ゆゅ", "よょ", "わゎ",
    )

    fun next(kana: Char): Char? {
        val cycle = cycles.firstOrNull { kana in it } ?: return null
        return cycle[(cycle.indexOf(kana) + 1) % cycle.length]
    }
}
