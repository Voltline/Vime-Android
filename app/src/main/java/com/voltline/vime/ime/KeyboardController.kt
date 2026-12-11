package com.voltline.vime.ime

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.voltline.vime.MainActivity
import com.voltline.vime.engine.Candidate
import com.voltline.vime.engine.Edit
import com.voltline.vime.engine.EngineData
import com.voltline.vime.engine.EngineState
import com.voltline.vime.engine.InputLanguage
import com.voltline.vime.engine.KeyboardLayout
import com.voltline.vime.engine.NativeEngine
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.concurrent.thread

/** What fills the keyboard below the strip, as on iOS. */
enum class Panel { Keyboard, Numbers, Symbols, Emoji, EmojiSearch, Settings, Clipboard, Edit, Candidates }

/** The system's key sounds differ for these. */
enum class KeySound { Standard, Delete, Space, Return }

data class SymbolGroup(val name: String, val items: List<String>)

/** Data from the engine that the keys and panels show (EngineHost+Keyboard.swift). */
class Catalogs(
    val symbols: List<SymbolGroup>, val emoji: List<SymbolGroup>, val tones: Map<String, List<String>>,
    val kaomoji: List<SymbolGroup>, val symbolVariants: Map<String, List<String>>,
)

/** Sends keys to Vime's input session and applies the edits it returns to
 *  the focused field. Also holds the keyboard's panel and Shift state. */
class KeyboardController(private val service: InputMethodService) {
    private val store = service.getSharedPreferences("keyboard", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())
    val prefs = KeyboardPrefs(service)
    val clipboard = ClipboardStore(service)

    var ready by mutableStateOf(false); private set
    var failed by mutableStateOf(false); private set
    var language by mutableStateOf(InputLanguage.entries[store.getInt("language", 0)]); private set
    var layout by mutableStateOf(KeyboardLayout.entries[store.getInt("layout", 0)]); private set
    var state by mutableStateOf(EngineState.empty); private set
    var panel by mutableStateOf(Panel.Keyboard); private set
    var shifted by mutableStateOf(false); private set
    var capsLocked by mutableStateOf(false); private set
    var swipes by mutableStateOf<Map<String, String>>(emptyMap()); private set
    var holds by mutableStateOf<Map<String, List<String>>>(emptyMap()); private set
    var catalogs by mutableStateOf<Catalogs?>(null); private set
    var expanded by mutableStateOf<List<Candidate>>(emptyList()); private set
    var emojiQuery by mutableStateOf(""); private set
    var emojiResults by mutableStateOf<List<String>>(emptyList()); private set
    var clipboardEntries by mutableStateOf<List<ClipboardEntry>>(emptyList()); private set
    /** The field's return action ("发送", "搜索"…), or null for a new line. */
    var returnAction by mutableStateOf<String?>(null); private set

    val composing: Boolean get() = state.composing
    val usesKana: Boolean get() = language == InputLanguage.Japanese && prefs.kanaLayout
    val usesNineKey: Boolean get() = language == InputLanguage.Chinese && layout == KeyboardLayout.NineKey

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener { recordClip() }

    fun start() {
        (service.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.addPrimaryClipChangedListener(clipListener)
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
                if (ok) {
                    apply(NativeEngine.setMode(language.code, layout.code))
                    NativeEngine.call("setLiveConversion", if (prefs.liveConversion) 1 else 0, "")
                    apply(NativeEngine.startInput())
                    refreshKeyInfo()
                }
            }
        }
    }

    fun stop() {
        (service.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.removePrimaryClipChangedListener(clipListener)
        clipboard.close()
    }

    // Keys

    /** A letter key: capitals while Shift is on, except in Japanese. */
    fun letter(value: String) {
        val upper = shifted && language != InputLanguage.Japanese
        if (shifted && !capsLocked) shifted = false
        type(if (upper) value.uppercase() else value)
    }

    fun type(text: String) = call { NativeEngine.type(text) } ?: commit(text)
    fun literal(text: String) = call { NativeEngine.insertLiteral(text) } ?: commit(text)
    fun select(index: Int) { call { NativeEngine.select(index) } }
    fun chooseSyllable(syllable: String) { call { NativeEngine.chooseSyllable(syllable) } }
    fun backspace() = call { NativeEngine.backspace() } ?: service.sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
    fun space() {
        if (language == InputLanguage.Japanese && shifted) { shifted = false; command("spaceAlternate") }
        else call { NativeEngine.space() } ?: commit(" ")
    }
    fun enter() = call { NativeEngine.enter() } ?: performReturn()
    fun kana(key: Int, flick: Int) { call { NativeEngine.kana(key, flick) } }
    fun kanaModifier() { call { NativeEngine.kanaModifier() } }
    fun kanaPunctuation(flick: Int) { call { NativeEngine.kanaPunctuation(flick) } }
    fun kanaAdvance() = command("kanaAdvance")
    fun kanaUndo() = command("kanaUndo")
    fun clearComposition() = command("clearComposition")

    /** ⌫ swiped up: clears what is being typed, or else the text from the
     *  line's start to the caret, and the suggestions with it. */
    fun deleteLine() {
        if (composing) { command("clearComposition"); command("dismissSuggestions"); return }
        val connection = service.currentInputConnection ?: return
        val before = connection.getTextBeforeCursor(4000, 0)?.toString().orEmpty()
        val line = before.substringAfterLast('\n')
        if (line.isNotEmpty()) connection.deleteSurroundingText(line.length, 0)
        if (ready) { command("dismissSuggestions"); updateLeftContext() }
    }
    fun reconvert() = command("reconvertCommit")
    fun dismissSuggestions() = command("dismissSuggestions")
    fun togglePrimaryVariant() = command("togglePrimaryVariant")

    /** Shift: a tap toggles, a second tap within 0.45 s locks capitals, as on iOS. */
    private var lastShift = 0L
    fun shift() {
        val now = System.currentTimeMillis()
        when {
            capsLocked -> { capsLocked = false; shifted = false; lastShift = 0 }
            shifted && now - lastShift < 450 -> { capsLocked = true; lastShift = 0 }
            else -> { shifted = !shifted; lastShift = now }
        }
    }

    /** 中/A: English inside the current language and back. */
    fun toggleEnglish() = command("toggleEnglish")

    /** A swipe up on the language key: Chinese and Japanese. */
    fun switchLanguage() = chooseLanguage(if (language == InputLanguage.Chinese) InputLanguage.Japanese else InputLanguage.Chinese)

    fun chooseLanguage(value: InputLanguage) { if (language != value) { language = value; modeChanged() } }
    fun setChineseLayout(value: KeyboardLayout) { if (layout != value) { layout = value; modeChanged() } }
    fun setKanaLayout(value: Boolean) { prefs.kanaLayout = value }
    fun setLiveConversion(value: Boolean) { prefs.liveConversion = value; command("setLiveConversion", if (value) 1 else 0) }

    // Panels

    fun open(next: Panel) {
        if (panel == Panel.Candidates && next != Panel.Candidates && ready) NativeEngine.call("setExpanded", 0, "")
        when (next) {
            Panel.Candidates -> {
                if (!ready) return
                NativeEngine.call("setExpanded", 1, "")
                loadExpanded()
            }
            Panel.Symbols, Panel.Emoji, Panel.EmojiSearch, Panel.Numbers -> loadCatalogs()
            Panel.Clipboard -> { recordClip(); clipboardEntries = clipboard.entries() }
            else -> {}
        }
        if (next == Panel.EmojiSearch) { emojiQuery = ""; emojiResults = emptyList() }
        panel = next
    }

    fun close() = open(Panel.Keyboard)

    fun selectExpanded(index: Int) { call { NativeEngine.call("selectExpanded", index, "") } }

    /** 缩短 (-1), 延长 (+1), 整句 (0) in the expanded panel. */
    fun adjustRange(delta: Int) = command("adjustRange", delta)

    private fun loadExpanded() {
        if (ready) expanded = parseCandidates(NativeEngine.call("expandedCandidates", 300, ""))
    }

    fun emojiType(letter: String) { emojiQuery += letter; searchEmoji() }
    fun emojiBackspace() { if (emojiQuery.isNotEmpty()) { emojiQuery = emojiQuery.dropLast(1); searchEmoji() } }
    private fun searchEmoji() {
        emojiResults = if (emojiQuery.isEmpty() || !ready) emptyList()
        else JSONObject(NativeEngine.call("emojiSearch", 0, emojiQuery)).optJSONArray("results").strings()
    }

    fun pasteEntry(entry: ClipboardEntry) { literal(entry.text) }
    fun pinEntry(entry: ClipboardEntry) { clipboard.setPinned(entry.id, !entry.pinned); clipboardEntries = clipboard.entries() }
    fun deleteEntry(entry: ClipboardEntry) { clipboard.delete(entry.id); clipboardEntries = clipboard.entries() }
    fun clearClipboard() { clipboard.clear(); clipboardEntries = clipboard.entries() }

    fun openAppSettings() {
        service.startActivity(Intent(service, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun hideKeyboard() { service.requestHideSelf(0) }

    // Text editing panel

    fun moveCaret(keyCode: Int) {
        if (composing) apply(NativeEngine.confirm())
        service.sendDownUpKeyEvents(keyCode)
    }

    fun selectAll() { service.currentInputConnection?.performContextMenuAction(android.R.id.selectAll) }
    fun copy() { service.currentInputConnection?.performContextMenuAction(android.R.id.copy) }
    fun paste() { service.currentInputConnection?.performContextMenuAction(android.R.id.paste) }

    // Feedback

    private val audio = service.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31)
        (service.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    else @Suppress("DEPRECATION") (service.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)

    /** Key down: the key sound and a tap as strong as the 振动 setting. */
    fun feedback(sound: KeySound = KeySound.Standard) {
        if (prefs.keySound) audio.playSoundEffect(when (sound) {
            KeySound.Standard -> AudioManager.FX_KEYPRESS_STANDARD
            KeySound.Delete -> AudioManager.FX_KEYPRESS_DELETE
            KeySound.Space -> AudioManager.FX_KEYPRESS_SPACEBAR
            KeySound.Return -> AudioManager.FX_KEYPRESS_RETURN
        }, 0.5f)
        val level = prefs.haptic
        if (level > 0f) vibrator?.takeIf { it.hasVibrator() }?.let {
            val amplitude = (level * 255).toInt().coerceIn(1, 255)
            runCatching { it.vibrate(VibrationEffect.createOneShot(12, if (it.hasAmplitudeControl()) amplitude else VibrationEffect.DEFAULT_AMPLITUDE)) }
        }
    }

    // Fields

    /** A new field, or the keyboard shown again. */
    fun startInput() {
        service.currentInputConnection?.finishComposingText()
        panel = Panel.Keyboard
        shifted = false; capsLocked = false
        returnAction = actionTitle(service.currentInputEditorInfo)
        if (ready) apply(NativeEngine.startInput()) else state = EngineState.empty
        updateLeftContext()
    }

    /** The keyboard hides: keep what is composed as typed. */
    fun finishInput() {
        if (ready && composing) apply(NativeEngine.confirm())
        service.currentInputConnection?.finishComposingText()
    }

    private fun modeChanged() {
        store.edit().putInt("language", language.ordinal).putInt("layout", layout.ordinal).apply()
        catalogs = null
        if (ready) { apply(NativeEngine.setMode(language.code, layout.code)); refreshKeyInfo() }
    }

    private fun refreshKeyInfo() {
        if (!ready) return
        val info = JSONObject(NativeEngine.call("keyInfo", 0, ""))
        swipes = info.optJSONObject("swipes").stringMap()
        holds = info.optJSONObject("holds").listMap()
    }

    private fun loadCatalogs() {
        if (catalogs != null || !ready) return
        val obj = JSONObject(NativeEngine.call("catalogs", 0, ""))
        fun groups(name: String) = obj.optJSONArray(name)?.let { list ->
            List(list.length()) { list.getJSONObject(it) }.map { SymbolGroup(it.getString("name"), it.getJSONArray("items").strings()) }
        }.orEmpty()
        catalogs = Catalogs(groups("symbols"), groups("emoji"), obj.optJSONObject("tones").listMap(),
            groups("kaomoji"), obj.optJSONObject("symbolVariants").listMap())
    }

    private fun command(name: String, value: Int = 0) { call { NativeEngine.call(name, value, "") } }

    private inline fun call(body: () -> String): Unit? {
        if (!ready) return null
        apply(body())
        return Unit
    }

    private fun commit(text: String) { service.currentInputConnection?.commitText(text, 1) }

    private fun recordClip() {
        val manager = service.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val text = runCatching { manager.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(service)?.toString() }.getOrNull()
        if (!text.isNullOrBlank()) clipboard.add(text)
    }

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
        val languageChanged = next.language != state.language
        state = next
        if (languageChanged) { refreshKeyInfo(); shifted = false; capsLocked = false }
        if (next.edits.isNotEmpty()) updateLeftContext()
        // The grid follows candidates the engine publishes later (after 缩短, say).
        if (panel == Panel.Candidates) {
            if (next.composing) loadExpanded() else { NativeEngine.call("setExpanded", 0, ""); panel = Panel.Keyboard }
        }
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

    private fun actionTitle(info: EditorInfo?): String? {
        val options = info?.imeOptions ?: return null
        if (options and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) return null
        return when (options and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_SEND -> "发送"
            EditorInfo.IME_ACTION_SEARCH -> "搜索"
            EditorInfo.IME_ACTION_GO -> "前往"
            EditorInfo.IME_ACTION_NEXT -> "下一项"
            EditorInfo.IME_ACTION_DONE -> "完成"
            else -> null
        }
    }
}

private fun JSONArray?.strings(): List<String> = this?.let { list -> List(list.length()) { list.getString(it) } }.orEmpty()
private fun JSONObject?.stringMap(): Map<String, String> = this?.let { obj -> obj.keys().asSequence().associateWith { obj.getString(it) } }.orEmpty()
private fun JSONObject?.listMap(): Map<String, List<String>> = this?.let { obj -> obj.keys().asSequence().associateWith { obj.getJSONArray(it).strings() } }.orEmpty()
private fun parseCandidates(json: String): List<Candidate> = JSONObject(json).optJSONArray("candidates")?.let { list ->
    List(list.length()) { list.getJSONObject(it) }.map { Candidate(it.getString("text"), if (it.has("note")) it.getString("note") else null) }
}.orEmpty()
