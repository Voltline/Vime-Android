package com.voltline.vime.ime

import android.content.ClipboardManager
import com.voltline.vime.diagnostics.DiagnosticLog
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
import com.voltline.vime.engine.GlyphSupport
import com.voltline.vime.engine.InputLanguage
import com.voltline.vime.engine.ChineseLayout
import com.voltline.vime.engine.NativeEngine
import com.voltline.vime.keyboard.KeyOverlay
import com.voltline.vime.keyboard.LetterHit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.concurrent.thread

/** What fills the keyboard below the strip, as on iOS. */
enum class EditStep { LineStart, LineEnd, WordLeft, WordRight }

/** KeyboardEditCommands' step planning: whole characters, words by the
 *  system's word boundaries (Chinese and Japanese included), a line break
 *  stopping each step. */
object EditSteps {
    fun lineStart(before: String) = before.length - (before.lastIndexOf('\n') + 1)
    fun lineEnd(after: String) = after.indexOf('\n').let { if (it < 0) after.length else it }

    fun wordLeft(before: String): Int {
        if (before.isEmpty()) return 0
        if (before.last() == '\n') return 1
        val lineStart = before.lastIndexOf('\n') + 1
        val words = java.text.BreakIterator.getWordInstance().apply { setText(before) }
        // The start of the last word, passing spaces and punctuation first.
        var end = words.last(); var start = words.previous()
        while (start != java.text.BreakIterator.DONE && before.substring(start, end).none { it.isLetterOrDigit() }) {
            end = start; start = words.previous()
        }
        val target = if (start == java.text.BreakIterator.DONE) lineStart else maxOf(start, lineStart)
        return maxOf(1, before.length - target)
    }

    fun wordRight(after: String): Int {
        if (after.isEmpty()) return 0
        if (after.first() == '\n') return 1
        val lineEnd = after.indexOf('\n').let { if (it < 0) after.length else it }
        val words = java.text.BreakIterator.getWordInstance().apply { setText(after) }
        var start = words.first(); var end = words.next()
        while (end != java.text.BreakIterator.DONE && after.substring(start, end).none { it.isLetterOrDigit() }) {
            start = end; end = words.next()
        }
        val target = if (end == java.text.BreakIterator.DONE) lineEnd else minOf(end, lineEnd)
        return maxOf(1, target)
    }
}

/** KeyboardTextNavigation.trailingWordDeletionCount: what one word step of a
 *  held ⌫ removes, in UTF-16 units: a line break alone; else trailing spaces,
 *  then a Latin word, up to two CJK characters, or one other character. */
object WordDeletion {
    fun length(before: String): Int {
        if (before.isEmpty()) return 0
        val breaks = java.text.BreakIterator.getCharacterInstance().apply { setText(before) }
        val clusters = ArrayList<String>()
        var end = breaks.last(); var start = breaks.previous()
        while (start != java.text.BreakIterator.DONE) { clusters += before.substring(start, end); end = start; start = breaks.previous() }
        fun cjk(c: String) = c.codePoints().anyMatch { Character.isIdeographic(it) || it in 0x3040..0x30FF }
        fun latin(c: String) = c == "'" || c == "_" || (!cjk(c) && c.codePoints().anyMatch { Character.isLetterOrDigit(it) })
        if (clusters[0].any { it == '\n' || it == '\r' }) return clusters[0].length
        var i = 0; var length = 0
        while (i < clusters.size && clusters[i].isBlank() && clusters[i].none { it == '\n' }) { length += clusters[i].length; i++ }
        if (i == clusters.size) return maxOf(1, length)
        val anchor = clusters[i]
        when {
            latin(anchor) -> while (i < clusters.size && latin(clusters[i])) { length += clusters[i].length; i++ }
            cjk(anchor) -> { var taken = 0; while (i < clusters.size && taken < 2 && cjk(clusters[i])) { length += clusters[i].length; i++; taken++ } }
            else -> length += anchor.length
        }
        return maxOf(1, length)
    }
}

/** EngineHost.layoutKeys: 双拼 hints under the letters and whether ; types a
 *  final, 仓颉/速成/五笔 roots, 注音's rows, and 2-beolsik jamo (plain, shifted). */
data class LayoutKeys(
    val hints: Map<String, String> = emptyMap(),
    val semicolon: Boolean = false,
    val roots: Map<String, String> = emptyMap(),
    val bopomofo: List<List<String>> = emptyList(),
    val korean: Map<String, List<String>> = emptyMap(),
) {
    companion object {
        fun parse(obj: JSONObject?): LayoutKeys {
            if (obj == null) return LayoutKeys()
            fun strings(o: JSONObject?) = o?.let { m -> m.keys().asSequence().associateWith { m.getString(it) } }.orEmpty()
            fun list(a: org.json.JSONArray?) = a?.let { l -> List(l.length()) { l.getString(it) } }.orEmpty()
            return LayoutKeys(
                strings(obj.optJSONObject("hints")), obj.optBoolean("semicolon"), strings(obj.optJSONObject("roots")),
                obj.optJSONArray("bopomofo")?.let { rows -> List(rows.length()) { list(rows.getJSONArray(it)) } }.orEmpty(),
                obj.optJSONObject("korean")?.let { m -> m.keys().asSequence().associateWith { list(m.getJSONArray(it)) } }.orEmpty(),
            )
        }
    }
}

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
    private val main = Handler(Looper.getMainLooper())
    val prefs = KeyboardPrefs(service)
    val clipboard = ClipboardStore(service)

    var ready by mutableStateOf(false); private set
    var failed by mutableStateOf(false); private set
    var language by mutableStateOf(prefs.openingLanguage); private set
    var layout by mutableStateOf(ChineseLayout.of(prefs.layout)); private set
    /** What the current layout's letter keys show (EngineHost.layoutKeys). */
    var layoutKeys by mutableStateOf(LayoutKeys()); private set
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
    /** A pin refused (the pin list is full), shown in place of the retention line for a while. */
    var clipboardNotice by mutableStateOf<String?>(null); private set
    /** A fresh copy offered in the toolbar for 10 s, as iOS's clipboard preview. */
    var clipboardOffer by mutableStateOf<String?>(null); private set
    /** The text the last ⌫ swipe removed, until the caret moves or anything else is typed. */
    var deletedLine by mutableStateOf<String?>(null); private set
    /** A language switch names itself on the space bar for 0.8 s, as on iOS. */
    var languageFlash by mutableStateOf<String?>(null); private set
    private val endFlash = Runnable { languageFlash = null }
    /** Lightweight in-keyboard notice banner (iOS KeyboardView+Notice). */
    var notice by mutableStateOf<String?>(null); private set
    private val endNotice = Runnable { notice = null }
    internal var editorField by mutableStateOf(EditorField(null)); private set
    private var active = false
    private var stopped = false
    private val engineListener: (String) -> Unit = { if (active && !stopped) apply(it) }
    private var temporaryEnglish = false
    private val pairs = SymbolPairs()
    internal val assistance = TypingAssistance(service, main, prefs) {
        discardLineUndo()
        command("dismissSuggestions")
        updateLeftContext(ownDeletion = true)
        updateEnglishAutoShift()
    }

    private fun refreshAssistance() {
        val allowed = ready && active && editorField.assists && !composing && glideCommit == null
        assistance.refresh(
            english = allowed && panel == Panel.Keyboard && state.english && !state.suppressEnglish && prefs.englishCompletion,
            numbers = allowed && panel == Panel.Numbers,
        )
    }
    private var deletedAt = -1
    /** The field's return action ("发送", "搜索"…), or null for a new line. */
    var returnAction by mutableStateOf<String?>(null); private set

    val composing: Boolean get() = state.composing
    val usesKana: Boolean get() = language == InputLanguage.Japanese && prefs.kanaLayout
    val usesNineKey: Boolean get() = language == InputLanguage.Chinese && layout == ChineseLayout.NineKey
    /** The language the keys type now: English inside any language takes QWERTY. */
    private val typing: String get() = state.language
    val usesBopomofo: Boolean get() = typing == "chinese" && layout == ChineseLayout.Bopomofo
    val usesKoreanTenKey: Boolean get() = typing == "korean" && prefs.koreanTenKey
    /** 2-beolsik jamo on the QWERTY letters. */
    val koreanLetters: Boolean get() = typing == "korean" && !prefs.koreanTenKey
    /** Shift's other use: 쌍자음 in Korean, capitals elsewhere. */
    val shiftTypesCapitals: Boolean get() = typing != "japanese"

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener { recordClip(offer = true) }
    private val expireOffer = Runnable { clipboardOffer = null }

    fun start() {
        (service.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.addPrimaryClipChangedListener(clipListener)
        thread(name = "vime-engine-data") {
            val resources = runCatching { EngineData.install(service) }.getOrNull()
            // The engine runs on the main thread, as Vime's sessions do on iOS.
            main.post {
                if (stopped) return@post
                val ok = resources != null && runCatching {
                    NativeEngine.listener = engineListener
                    NativeEngine.open(service, File(service.filesDir, "vime").path, resources.path,
                        File(service.cacheDir, "vime").path)
                }.getOrDefault(false)
                // As iOS logs each session: the engine that serves it, and
                // why the native engine does not when it is turned on.
                NativeEngine.fallbackReason?.let {
                    DiagnosticLog.record(DiagnosticLog.Event.EngineFallback, tags = mapOf("language" to language.diagnosticName, "reason" to it))
                }
                if (ok) DiagnosticLog.record(DiagnosticLog.Event.SessionCreated,
                    tags = mapOf("engine" to NativeEngine.kind.tag, "language" to language.diagnosticName))
                ready = ok; failed = !ok
                if (ok) {
                    syncFieldPrivacy()
                    apply(NativeEngine.setMode(language.code, if (language == InputLanguage.Chinese) layout.code else 0))
                    pushPreferences()
                    apply(NativeEngine.startInput())
                    adaptToField()
                    refreshSelection()
                    refreshKeyInfo()
                    updateLeftContext()
                    updateEnglishAutoShift()
                }
            }
        }
    }

    private fun syncFieldPrivacy() {
        if (ready) NativeEngine.call("privateInput", if (editorField.privateInput) 1 else 0, "")
    }

    fun trimMemory(level: Int = 0) {
        DiagnosticLog.record(DiagnosticLog.Event.MemoryWarning, DiagnosticLog.memory() + ("level" to level.toDouble()),
            mapOf("engine" to NativeEngine.kind.tag))
        if (ready) {
            NativeEngine.call("handleMemoryPressure", 0, "")
            DiagnosticLog.record(DiagnosticLog.Event.MemoryPressureHandled, DiagnosticLog.memory(), mapOf("engine" to NativeEngine.kind.tag))
        }
    }

    fun stop() {
        stopped = true
        clearSelection()
        originalSelection = null
        if (ready && NativeEngine.listener === engineListener) NativeEngine.listener = null
        active = false
        assistance.reset()
        (service.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.removePrimaryClipChangedListener(clipListener)
        clipboard.close()
    }

    // Keys

    /** A letter key: capitals while Shift is on, except in Japanese. */
    fun letter(value: String) {
        // 2-beolsik: the key's jamo, its double consonant (or ㅒ ㅖ) with Shift.
        if (koreanLetters) {
            val jamo = layoutKeys.korean[value]?.getOrNull(if (shifted) 1 else 0)
            if (jamo != null) {
                if (shifted && !capsLocked) shifted = false
                type(jamo); return
            }
        }
        val upper = shifted && shiftTypesCapitals
        if (shifted && !capsLocked) shifted = false
        type(if (upper) value.uppercase() else value)
    }

    // The Korean 천지인 pad (KeyboardView+Cheonjiin).
    fun cheonjiin(stroke: String) = command("cheonjiin", stroke)
    fun cheonjiinPunctuation() = command("cheonjiinPunctuation")
    fun cheonjiinNext() = command("cheonjiinNext")

    fun type(text: String) {
        if (editorField.password) commit(text) else call {
            val frame = NativeEngine.type(text)
            // The native engine rejects a key its layout cannot take; the
            // frame still carries the state. Insert the key as typed rather
            // than drop it (the old engine never refused one).
            if (NativeEngine.kind == NativeEngine.Kind.Native && NativeEngine.failure(frame) != null &&
                text.codePointCount(0, text.length) == 1) NativeEngine.insertLiteral(text) else frame
        } ?: commit(text)
    }

    fun literal(text: String) {
        if (editorField.password) { commit(text); return }
        val closing = SymbolPairs.closingFor(text)
        if (ready && prefs.autoPairBrackets && editorField.assists && (closing != null || pairs.active)) {
            if (closing != null && composing) apply(NativeEngine.confirm())
            val connection = service.currentInputConnection
            val context = if (!composing) connection?.typingContext() else null
            if (connection != null && context != null) {
                if (closing != null) {
                    // A zero cursor position leaves the caret just before the closing mark.
                    connection.beginBatchEdit()
                    try {
                        call { NativeEngine.insertLiteral(text) }
                        if (connection.commitText(closing, 0)) pairs.remember(context.before, text)
                    } finally {
                        connection.endBatchEdit()
                    }
                    updateLeftContext()
                    return
                }
                if (pairs.matches(context, text)) {
                    pairs.pop()
                    moveCursor(1, 0)
                    return
                }
            }
        }
        call { NativeEngine.insertLiteral(text) } ?: commit(text)
    }

    fun insertEmoji(value: String) {
        literal(value)
        if (!editorField.privateInput) prefs.recordEmoji(value)
    }

    // Hit correction and touch calibration (iOS's KeyboardView+HitCorrection).

    private fun letterRect(rect: androidx.compose.ui.geometry.Rect) = org.json.JSONObject()
        .put("x", rect.left.toDouble()).put("y", rect.top.toDouble()).put("w", rect.width.toDouble()).put("h", rect.height.toDouble())

    private val landscape get() = service.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val prolongedRow get() = prefs.prolongedKey && state.prolonged != null
    /** The one-handed side the keys show on (0 off, 1 left, 2 right), as drawn. */
    var oneHandedShowing = 0
    /** KeyboardView.hitCalibrationBucket: one-handed keys learn apart from the full width. */
    private val calibrationBucket get() = when (oneHandedShowing) {
        1 -> "oneHandedLeft"; 2 -> "oneHandedRight"; else -> if (landscape) "landscape" else "portrait"
    }
    /** The nine-key, kana or 천지인 pad shows: its keys calibrate without a language prior. */
    private val padShowing get() = panel == Panel.Keyboard && !state.english && (usesNineKey || usesKana || usesKoreanTenKey)

    fun resolveLetter(overlay: KeyOverlay, letter: Char, point: androidx.compose.ui.geometry.Offset, iki: Long?): LetterHit? {
        if (!ready || editorField.privateInput || panel != Panel.Keyboard) return null
        val keys = org.json.JSONArray()
        for ((key, slot) in overlay.letters) keys.put(letterRect(slot.rect).put("l", key.toString()))
        val input = org.json.JSONObject()
            .put("x", point.x.toDouble()).put("y", point.y.toDouble()).put("touched", letter.toString())
            .put("iki", iki ?: -1).put("prior", !padShowing && !capsLocked && !(shifted && shiftTypesCapitals) && (!state.english || editorField.assists))
            .put("pad", padShowing)
            .put("held", overlay.heldLetters)
            .put("bucket", calibrationBucket).put("prolonged", prolongedRow).put("keys", keys)
        val out = runCatching { org.json.JSONObject(NativeEngine.call("resolveLetterTap", 0, input.toString())) }.getOrNull() ?: return null
        val resolved = out.optString("letter").firstOrNull() ?: return null
        val body = out.optJSONArray("body") ?: return null
        val left = body.optDouble(0).toFloat(); val top = body.optDouble(1).toFloat()
        return LetterHit(resolved, out.optString("raw").firstOrNull() ?: letter, out.optBoolean("calibrated"), out.optBoolean("corrected"),
            androidx.compose.ui.geometry.Rect(left, top, left + body.optDouble(2).toFloat(), top + body.optDouble(3).toFloat()))
    }

    fun letterTapDone(hit: LetterHit, point: androidx.compose.ui.geometry.Offset) {
        if (!ready || editorField.privateInput) return
        val input = org.json.JSONObject()
            .put("letter", hit.letter.toString()).put("raw", hit.raw.toString())
            .put("x", point.x.toDouble()).put("y", point.y.toDouble())
            .put("body", org.json.JSONArray().put(hit.body.left.toDouble()).put(hit.body.top.toDouble()).put(hit.body.width.toDouble()).put(hit.body.height.toDouble()))
            .put("calibrated", hit.calibrated).put("corrected", hit.corrected)
            .put("bucket", calibrationBucket).put("prolonged", prolongedRow).put("pad", padShowing)
        NativeEngine.call("letterTapDone", 0, input.toString())
    }

    // A long press on a candidate (iOS's KeyboardForgetPrompt).

    /** The bubble under a long-pressed candidate: its characters, and forgetting it. */
    class ForgetPrompt(val index: Int, val expanded: Boolean, val forget: String?, val characters: List<String>,
                       val anchor: androidx.compose.ui.geometry.Rect)
    var forgetPrompt by mutableStateOf<ForgetPrompt?>(null); private set

    fun promptForget(index: Int, expanded: Boolean, anchor: androidx.compose.ui.geometry.Rect) {
        if (!ready) return
        val out = runCatching { org.json.JSONObject(NativeEngine.call("candidateActions", index, if (expanded) "expanded" else "")) }.getOrNull() ?: return
        val characters = out.optJSONArray("characters")?.let { a -> List(a.length()) { a.optString(it) } }.orEmpty()
        val forget = out.optString("forget").takeIf { out.has("forget") }
        if (forget == null && characters.isEmpty()) return
        feedback()
        forgetPrompt = ForgetPrompt(index, expanded, forget, characters, anchor)
    }

    fun dismissForget() { forgetPrompt = null }

    fun showNotice(message: String, durationMs: Long = 2200L) {
        notice = message
        main.removeCallbacks(endNotice)
        main.postDelayed(endNotice, durationMs)
    }

    fun leaveOneHanded() {
        feedback()
        prefs.oneHanded = 0
    }

    fun confirmForget() {
        val prompt = forgetPrompt ?: return
        forgetPrompt = null
        feedback()
        apply(NativeEngine.call("forgetCandidate", prompt.index, if (prompt.expanded) "expanded" else ""))
        if (prompt.expanded) loadExpanded()
        prompt.forget?.let { showNotice("已删除学习记录") }
    }

    fun chooseCandidateCharacter(offset: Int) {
        val prompt = forgetPrompt ?: return
        forgetPrompt = null
        feedback()
        call { NativeEngine.call("chooseCharacter", prompt.index, (if (prompt.expanded) "expanded:" else "") + offset) }
    }

    /** The logo: quick settings, and back; from 文本编辑 it opens settings. */
    fun toggleSettings() = open(if (panel == Panel.Settings) Panel.Keyboard else Panel.Settings)
    fun select(index: Int) {
        // The position only, never the candidate (iOS NativeInputSession).
        DiagnosticLog.count("select.${if (state.composing) "composition" else "suggestion"}.index.${minOf(index, 10)}")
        call { NativeEngine.select(index) }
    }
    fun chooseSyllable(syllable: String) {
        if (state.stale || syllable !in state.syllables) return
        if (panel == Panel.Candidates && syllable == state.syllable) return
        call { NativeEngine.chooseSyllable(syllable) }
    }
    fun backspace() {
        if (state.english && !composing && editorField.assists && assistance.undo()) return
        assistance.reset()
        if (!composing && pairs.active && editorField.assists) {
            val connection = service.currentInputConnection
            val context = connection?.typingContext()
            if (context != null && pairs.matches(context) && connection.deleteSurroundingText(1, 1)) {
                pairs.pop()
                command("dismissSuggestions")
                updateLeftContext(ownDeletion = true)
                return
            }
        }
        if (glideCommit != null && deleteGlideWord()) return
        call { NativeEngine.backspace() } ?: service.sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
    }

    /** ⌫ held past 1.2 s: two letters of a composition, else a word. */
    fun deleteWordBackward() {
        if (editorField.password) { backspace(); return }
        if (composing) { backspace(); if (composing) backspace(); return }
        val connection = service.currentInputConnection ?: return
        val length = WordDeletion.length(connection.getTextBeforeCursor(200, 0)?.toString().orEmpty())
        if (length <= 1) { backspace(); return }
        discardLineUndo()
        connection.deleteSurroundingText(length, 0)
        if (ready) { command("dismissSuggestions"); updateLeftContext(ownDeletion = true) }
    }

    /** The space bar held or a key swiped sideways: caret steps; vertical ones are lines. */
    fun moveCursor(x: Int, y: Int) {
        if (ready && composing) apply(NativeEngine.confirm())
        // Sideways steps set the caret directly: key events sent in a burst can be dropped.
        val extracted = if (x != 0 && !editorField.password) service.currentInputConnection?.getExtractedText(android.view.inputmethod.ExtractedTextRequest(), 0) else null
        // The extracted text can lag the field (a commit still on its way), so
        // its selection may sit outside it; the caret is clamped, and an
        // unknown selection falls back to arrow keys.
        val known = extracted?.text != null && maxOf(extracted.selectionStart, extracted.selectionEnd) >= 0
        if (extracted != null && known) {
            val text = extracted.text.toString()
            var caret = maxOf(extracted.selectionStart, extracted.selectionEnd).coerceIn(0, text.length)
            repeat(kotlin.math.abs(x)) {
                caret = when {
                    x < 0 && caret > 0 -> runCatching { text.offsetByCodePoints(caret, -1) }.getOrDefault(caret - 1)
                    x > 0 && caret < text.length -> runCatching { text.offsetByCodePoints(caret, 1) }.getOrDefault(caret + 1)
                    else -> caret
                }
            }
            caret += extracted.startOffset
            service.currentInputConnection?.setSelection(caret, caret)
        } else repeat(kotlin.math.abs(x)) { service.sendDownUpKeyEvents(if (x < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT) }
        repeat(kotlin.math.abs(y)) { service.sendDownUpKeyEvents(if (y < 0) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN) }
        feedback(KeySound.Standard, light = true)
    }

    /** Return held on a Send key: what is typed goes in, then a line break instead of sending. */
    val sendsOnReturn: Boolean
        get() = (service.currentInputEditorInfo?.imeOptions ?: 0).let {
            it and EditorInfo.IME_FLAG_NO_ENTER_ACTION == 0 && it and EditorInfo.IME_MASK_ACTION == EditorInfo.IME_ACTION_SEND
        }
    fun insertLineBreak() { if (ready && composing) apply(NativeEngine.confirm()); commit("\n") }
    fun space() {
        if (glideCommit != null && consumeSpaceAfterGlide()) return
        if (typing == "japanese" && !composing && shifted) { shifted = false; command("spaceAlternate"); return }
        if (ready && state.english && !composing && editorField.assists &&
            (prefs.englishDoubleSpacePeriod || prefs.englishContractions) && assistance.space()) return
        call { NativeEngine.space() } ?: commit(" ")
        updateEnglishAutoShift()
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
        if (editorField.password) return
        if (ready) NativeEngine.call("calibrationBackspace", 1, "")
        // With a composition the swipe takes only the composition, as on iOS.
        if (composing) { command("clearComposition"); command("dismissSuggestions"); return }
        val connection = service.currentInputConnection ?: return
        val selected = connection.getSelectedText(0)?.toString().orEmpty()
        val before = connection.getTextBeforeCursor(4000, 0)?.toString().orEmpty()
        val line = before.substringAfterLast('\n')
        if (line.isEmpty() && selected.isEmpty()) return
        connection.beginBatchEdit()
        if (selected.isNotEmpty()) connection.commitText("", 1)
        if (line.isNotEmpty()) connection.deleteSurroundingText(line.length, 0)
        connection.endBatchEdit()
        deletedLine = line + selected
        deletedAt = caret() ?: -1
        if (ready) { command("dismissSuggestions"); updateLeftContext(ownDeletion = true) }
    }

    /** What ⌫'s stepwise swipe has taken so far, for its caption. */
    var deleteStepsTaken by mutableStateOf(""); private set

    /** ⌫'s stepwise swipe began (EngineHost+DeleteSteps). */
    fun deleteStepsBegin() {
        deleteStepsTaken = ""
        if (!ready || editorField.password) return
        assistance.reset()
        discardLineUndo()
        updateLeftContext()
        deleteStepsCall("deleteStepsBegin", 0)
    }

    /** One step of ⌫'s stepwise swipe: below zero deletes that many
     *  characters, above zero gives back that many of them. */
    fun deleteStep(count: Int) {
        if (count == 0) return
        if (!ready || editorField.password) {
            // Nothing to give back from a password field.
            if (count < 0) repeat(-count) { service.sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL) }
        } else deleteStepsCall("deleteStep", count)
        if (count < 0) feedback(KeySound.Delete) else feedback(KeySound.Standard, light = true)
    }

    private fun deleteStepsCall(name: String, value: Int) {
        val json = NativeEngine.call(name, value, "")
        deleteStepsTaken = runCatching { org.json.JSONObject(json).optString("deleteTaken") }.getOrDefault("")
        apply(json)
    }

    /** ↶ in the toolbar: puts back what the last swipe removed. */
    fun undoLineDeletion() {
        val text = deletedLine ?: return
        discardLineUndo()
        service.currentInputConnection?.commitText(text, 1)
        updateLeftContext()
    }

    private fun discardLineUndo() { deletedLine = null; deletedAt = -1 }

    /** A selection can change while the offline reading is being looked up. */
    var selectedForConversion by mutableStateOf<String?>(null); private set
    var originalSelection by mutableStateOf<String?>(null); private set
    private var selectionRequest: java.util.concurrent.Future<*>? = null
    private var selectionGeneration = 0L
    private var selectionArgs: String? = null

    private fun clearSelection() {
        selectionRequest?.cancel(false)
        selectionRequest = null
        selectionGeneration++
        selectedForConversion = null
        selectionArgs = null
    }

    private fun selectedText(): String? {
        if (!active || !ready || composing || !editorField.assists || panel != Panel.Keyboard ||
            state.language !in listOf("japanese", "chinese")) return null
        return service.currentInputConnection?.getSelectedText(0)?.toString()?.takeIf { it.length in 1..60 }
    }

    private fun refreshSelection() {
        clearSelection()
        val text = selectedText() ?: return
        val generation = selectionGeneration
        selectionRequest = SelectionReading.request(text, state.language == "japanese") { args ->
            if (generation != selectionGeneration || selectedText() != text) return@request
            if (JSONObject(NativeEngine.call("selectionReading", 0, args)).has("reading")) {
                selectionArgs = args
                selectedForConversion = text
            }
        }
    }

    fun convertSelection() {
        val args = selectionArgs ?: return
        val original = selectedForConversion ?: return
        clearSelection()
        if (selectedText() != original) return
        val result = NativeEngine.call("selectionReading", 1, args)
        if (result == "{}") return
        originalSelection = original
        apply(result)
    }

    fun restoreSelection() {
        val original = originalSelection ?: return
        val connection = service.currentInputConnection ?: return
        if (!composing || !connection.getSelectedText(0).isNullOrEmpty() ||
            connection.getTextBeforeCursor(state.preedit.length, 0)?.toString() != state.preedit) return
        if (panel == Panel.Candidates) close()
        apply(NativeEngine.call("restoreSelection", 0, original))
    }

    fun selectionChanged(start: Int, end: Int, candidatesStart: Int = -1, candidatesEnd: Int = -1) {
        if (!active) return
        fieldSelection = start to end
        if (candidatesStart >= 0) composingStart = candidatesStart
        if (caretMovedInComposition(start, end, candidatesStart, candidatesEnd)) return
        if (start != end && start >= 0 && end >= 0 && kotlin.math.abs(start - end) <= 60) refreshSelection()
        else clearSelection()
        if (start != end) assistance.reset() else assistance.caretChanged()
        if (glideCommit != null && !applyingGlide && activeGlideCommit() == null) glideCommit = null
        if (deletedLine != null && (start != end || start != deletedAt)) discardLineUndo()
        updateLeftContext(ownDeletion = false)
    }

    /** Where the marked text starts in the field, from the last selection update that had one. */
    private var composingStart = -1

    /** A tap inside open Chinese pinyin: the engine moves its caret there,
     *  so later keys and ⌫ act at it. Updates the keyboard's own edits cause
     *  put the caret where the state has it, or come from an older marked
     *  text (a different length), and change nothing. */
    private fun caretMovedInComposition(start: Int, end: Int, candidatesStart: Int, candidatesEnd: Int): Boolean {
        if (!ready || start != end || candidatesStart < 0 || !state.composing || state.language != "chinese") return false
        val length = state.preedit.length
        if (candidatesEnd - candidatesStart != length) return false
        val offset = start - candidatesStart
        val shown = state.caret ?: length
        if (offset == shown) return false
        // Inside the pinyin, or back to its end from inside.
        if (offset <= 0 || offset > length || (offset == length && state.caret == null)) return false
        val json = NativeEngine.call("moveCaret", offset, "")
        if (org.json.JSONObject(json).optBoolean("unhandled")) return false
        apply(json)
        return true
    }

    private fun caret(): Int? = service.currentInputConnection
        ?.getExtractedText(android.view.inputmethod.ExtractedTextRequest(), 0)
        ?.let { it.startOffset + it.selectionEnd }
    // MARK: Glide typing (KeyboardView+Glide)

    /** A word typed by gliding over the letters, still last before the caret
     *  with its automatic space; `alternatives` are the other words it could
     *  mean, best first. */
    data class GlideCommit(val inserted: String, val alternatives: List<String>, val glided: Boolean = true)

    var glideCommit by mutableStateOf<GlideCommit?>(null); private set
    private var applyingGlide = false

    /** Glides type on the English letter keys while the setting is on; the
     *  sideways caret swipe on those keys is off then. Not in email or web
     *  address fields: a glided word brings its own spaces, which break an
     *  address ("john @", "apple. "). */
    val glideTypingActive: Boolean get() =
        prefs.glideTyping && state.english && panel == Panel.Keyboard && editorField.assists

    /** The finger lifted: the letters' centres and the path, in dp (iOS
     *  points), go to the classifier; the best word goes in with its spaces. */
    fun finishGlide(overlay: com.voltline.vime.keyboard.KeyOverlay, points: List<androidx.compose.ui.geometry.Offset>) {
        if (!ready || !glideTypingActive) return
        val density = service.resources.displayMetrics.density
        val keys = JSONObject()
        val widths = mutableListOf<Float>(); val heights = mutableListOf<Float>()
        for ((letter, slot) in overlay.letters) {
            val lower = letter.lowercaseChar()
            if (lower !in 'a'..'z') continue
            keys.put(lower.toString(), org.json.JSONArray().put(slot.rect.center.x / density).put(slot.rect.center.y / density))
            widths += slot.rect.width / density; heights += slot.rect.height / density
        }
        if (keys.length() < 26) return
        widths.sort(); heights.sort()
        val path = org.json.JSONArray()
        for (point in points) path.put(org.json.JSONArray().put(point.x / density).put(point.y / density))
        val request = JSONObject().put("keys", keys)
            .put("size", org.json.JSONArray().put(widths[widths.size / 2]).put(heights[heights.size / 2]))
            .put("points", path)
        val words = JSONObject(NativeEngine.call("glide", 0, request.toString())).optJSONArray("words").strings()
        val best = words.firstOrNull() ?: return
        // A field that capitalizes every letter keeps Shift on after each one,
        // so a glided word comes out the way tapped letters would.
        val allCapitals = shifted && prefs.englishAutoCapitalize &&
            (service.currentInputEditorInfo?.inputType ?: 0) and android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS != 0
        val upper = (capsLocked || allCapitals) && shiftTypesCapitals
        val capitalize = shifted && shiftTypesCapitals
        val shape: (String) -> String = { word ->
            when {
                upper -> word.uppercase()
                capitalize && word.isNotEmpty() -> word.substring(0, 1).uppercase() + word.substring(1)
                else -> word
            }
        }
        if (shifted && !capsLocked) shifted = false
        val connection = service.currentInputConnection
        val before = connection?.getTextBeforeCursor(64, 0)?.toString().orEmpty()
        val next = connection?.getTextAfterCursor(1, 0)?.toString()?.firstOrNull()
        val space = if (glideNeedsLeadingSpace(before)) " " else ""
        val commit = GlideCommit(shape(best) + autoSpace(next), words.drop(1).map(shape))
        feedback()
        glideCommit = commit
        applyingGlide = true
        literal(space + commit.inserted)
        applyingGlide = false
        updateEnglishAutoShift()
    }

    /** The glided word still last before the caret, with its space. */
    private fun activeGlideCommit(): GlideCommit? {
        val commit = glideCommit ?: return null
        if (composing) return null
        val connection = service.currentInputConnection ?: return null
        if (!connection.getSelectedText(0).isNullOrEmpty()) return null
        val before = connection.getTextBeforeCursor(commit.inserted.length, 0)?.toString() ?: return null
        return commit.takeIf { before == it.inserted }
    }

    /** The glide's other words for the candidate bar, while it still stands. */
    val glideAlternatives: List<String> get() = glideCommit?.takeIf { glideTypingActive && !composing }?.alternatives.orEmpty()

    /** A candidate replaces the glided word; the replaced word becomes an
     *  alternative, so the choice can be undone from the bar. */
    fun chooseGlideAlternative(word: String) {
        val commit = activeGlideCommit() ?: run { glideCommit = null; return }
        feedback()
        val space = if (commit.inserted.endsWith(" ")) " " else ""
        val connection = service.currentInputConnection
        applyingGlide = true
        connection?.beginBatchEdit()
        connection?.deleteSurroundingText(commit.inserted.length, 0)
        commit(word + space)
        connection?.endBatchEdit()
        applyingGlide = false
        val old = commit.inserted.trim()
        glideCommit = GlideCommit(word + space, listOf(old) + commit.alternatives.filter { it != word }, commit.glided)
        updateLeftContext(ownDeletion = true)
    }

    fun dismissGlideAlternatives() { glideCommit = null }

    /** Space right after a glide: the word already has its space. */
    private fun consumeSpaceAfterGlide(): Boolean {
        val active = activeGlideCommit()
        glideCommit = null
        if (active?.inserted?.endsWith(" ") != true) return false
        feedback()
        return true
    }

    /** Delete right after a glide removes the whole word and its space. */
    private fun deleteGlideWord(): Boolean {
        val commit = activeGlideCommit()
        glideCommit = null
        if (commit == null || !commit.glided) return false
        service.currentInputConnection?.deleteSurroundingText(commit.inserted.length, 0)
        dismissSuggestions()
        updateLeftContext(ownDeletion = true)
        updateEnglishAutoShift()
        return true
    }

    /** Punctuation or a closing bracket typed right after a glide goes before
     *  its space: "word, ", "(word) ". */
    private fun glidePunctuationEdits(edits: List<Edit>): List<Edit> {
        val insert = edits.singleOrNull() as? Edit.Insert ?: return edits
        if (insert.text.length != 1 || insert.text !in GLIDE_PUNCTUATION) return edits
        if (activeGlideCommit()?.inserted?.endsWith(" ") != true) return edits
        return listOf(Edit.Delete(1), Edit.Insert(insert.text + " "))
    }

    fun reconvert() = command("reconvertCommit")
    fun dismissSuggestions() = command("dismissSuggestions")
    fun togglePrimaryVariant() {
        command("togglePrimaryVariant")
        if (ready && typing == "chinese") {
            if (layout.traditionalByDefault) prefs.traditionalChineseTraditionalLayouts = state.traditional
            else prefs.traditionalChinese = state.traditional
            pushPreferences()
        }
    }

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
    fun toggleEnglish() {
        if (editorField.password) return
        temporaryEnglish = false
        command("toggleEnglish")
    }

    /** The other languages turned on, which a swipe up on the language key
     *  switches to (KeyboardView.quickSwitchLanguages): with three on, up-left
     *  takes the first and up-right the second. */
    val quickSwitchLanguages: List<InputLanguage> get() = prefs.enabledLanguages.filter { it != language }

    fun switchLanguage(index: Int = 0) { quickSwitchLanguages.getOrNull(index)?.let(::chooseLanguage) }

    fun chooseLanguage(value: InputLanguage) {
        if (language == value || value !in prefs.enabledLanguages) return
        if (editorField.password) return
        restoreFieldLanguage()
        DiagnosticLog.record(DiagnosticLog.Event.LanguageSwitched, tags = mapOf("from" to language.diagnosticName,
            "to" to value.diagnosticName, "engine" to NativeEngine.kind.tag))
        language = value; modeChanged()
    }
    fun setChineseLayout(value: ChineseLayout) {
        if (layout == value) return
        layout = value
        DiagnosticLog.record(DiagnosticLog.Event.LayoutChanged, tags = mapOf("chineseLayout" to value.diagnosticName,
            "shuangpin" to prefs.shuangpinScheme, "kana" to prefs.kanaLayout.toString(), "koreanTenKey" to prefs.koreanTenKey.toString()))
        modeChanged()
    }
    fun setKoreanTenKey(value: Boolean) { prefs.koreanTenKey = value; pushPreferences() }
    fun setKanaLayout(value: Boolean) { prefs.kanaLayout = value }
    fun setLiveConversion(value: Boolean) { prefs.liveConversion = value; pushPreferences() }

    /** The app's settings, applied to the sessions as iOS's reloadPreferences does. */
    private var pushedPreferences: String? = null
    private fun pushPreferences() {
        if (!ready) return
        val json = prefs.engineJSON()
        if (json == pushedPreferences) return
        pushedPreferences = json
        apply(NativeEngine.call("setPreferences", 0, json))
    }

    // Panels

    fun open(next: Panel) {
        if (panel == Panel.Candidates && next != Panel.Candidates && ready) NativeEngine.call("setExpanded", 0, "")
        when (next) {
            Panel.Candidates -> {
                if (!ready) return
                // Increasing Rime's candidate limit queues work. Publish its stale
                // state before the first tap so the column cannot select old input.
                apply(NativeEngine.call("setExpanded", 1, ""))
                if (state.stale) expanded = emptyList() else loadExpanded()
            }
            Panel.Symbols, Panel.Emoji, Panel.EmojiSearch, Panel.Numbers -> loadCatalogs()
            Panel.Clipboard -> {
                recordClip()
                clipboardEntries = if (prefs.clipboardHistory && !editorField.privateInput) clipboard.entries() else emptyList()
            }
            else -> {}
        }
        if (next == Panel.EmojiSearch) { emojiQuery = ""; searchEmoji() }
        if (next == Panel.Numbers && panel != Panel.Numbers) numberSymbols = false
        if (next != Panel.Edit) selecting = false
        panel = next
        if (next == Panel.Keyboard) refreshSelection() else clearSelection()
        assistance.reset()
        refreshAssistance()
    }

    fun close() = open(Panel.Keyboard)

    /** The full number layout's #+= / 123 page. */
    var numberSymbols by mutableStateOf(false); private set
    fun toggleNumberSymbols() { numberSymbols = !numberSymbols }

    fun numberKey(value: String) {
        val digits = value.isNotEmpty() && value.all { it in '0'..'9' }
        val convert = state.convertsNumbers && prefs.japaneseNumberForms && editorField.assists
        val numeric = state.preedit.isNotEmpty() && state.preedit.all { it in "0123456789０１２３４５６７８９.．" }
        if ((digits && (convert || (composing && !state.convertsNumbers))) ||
            (composing && !numeric && value in compositionSymbols)) type(value) else literal(value)
    }

    /** Symbols that continue the composition rather than end it. The native
     *  host reports only a number's decimal point, so add the marks the old
     *  sessions took, as iOS NativeInputSession does: the pinyin separator,
     *  and in Japanese the apostrophe of kan'i, hyphen, prolonged mark and @. */
    private val compositionSymbols: Set<String> get() =
        if (NativeEngine.kind != NativeEngine.Kind.Native) state.compositionSymbols
        else state.compositionSymbols + when (state.language) {
            "chinese" -> setOf("'")
            "japanese" -> setOf("'", "-", "ー", "@")
            else -> emptySet()
        }

    fun chooseNumberForm(form: String) {
        if (!composing || form !in state.numberForms) return
        command("clearComposition")
        literal(form)
    }

    fun selectExpanded(index: Int) {
        DiagnosticLog.count("select.expanded.index.${minOf(index, 50) / 10 * 10}")
        call { NativeEngine.call("selectExpanded", index, "") }
    }

    /** 缩短 (-1), 延长 (+1), 整句 (0) in the expanded panel. */
    fun adjustRange(delta: Int) = command("adjustRange", delta)

    private fun loadExpanded() {
        if (ready) expanded = parseCandidates(NativeEngine.call("expandedCandidates", 300, ""))
    }

    fun emojiType(letter: String) { emojiQuery = (emojiQuery + letter).take(64); searchEmoji() }
    fun emojiBackspace() { if (emojiQuery.isNotEmpty()) { emojiQuery = emojiQuery.dropLast(1); searchEmoji() } }
    private fun searchEmoji() {
        emojiResults = if (!ready) emptyList()
        else if (emojiQuery.isEmpty()) {
            if (editorField.privateInput) emptyList() else prefs.emojiRecents.filter(GlyphSupport::canDisplayCluster)
        } else JSONObject(NativeEngine.call("emojiSearch", 0, emojiQuery)).optJSONArray("results").strings()
            .map { prefs.emojiTones[it] ?: it }
            .filter(GlyphSupport::canDisplayCluster)
    }

    /** A history entry: back to the letters, the composition committed, then the text. */
    fun pasteEntry(entry: ClipboardEntry) {
        insertClipboardText(entry.text)
        if (clipboardOffer == entry.text) consumeOffer()
    }
    fun pinEntry(entry: ClipboardEntry) {
        if (!clipboard.setPinned(entry.id, !entry.pinned)) {
            val note = "固定的条目已满，请先取消固定"
            clipboardNotice = note
            main.postDelayed({ if (clipboardNotice == note) clipboardNotice = null }, 4000)
        }
        clipboardEntries = clipboard.entries()
    }
    fun clearClipboard() { clipboard.clear(); clipboardEntries = clipboard.entries() }

    fun pasteOffer() { val text = clipboardOffer ?: return; insertClipboardText(text); consumeOffer() }
    fun consumeOffer() { main.removeCallbacks(expireOffer); clipboardOffer = null }

    private fun insertClipboardText(text: String) {
        panel = Panel.Keyboard
        if (ready && composing) apply(NativeEngine.confirm())
        commit(text)
        if (ready) { command("dismissSuggestions"); updateLeftContext(ownDeletion = false) }
    }

    fun openAppSettings(page: String? = null) {
        val intent = Intent(service, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (page != null) intent.putExtra("open_page", page)
        service.startActivity(intent)
    }

    fun tabletSymbol(value: String) {
        if (!capsLocked) shifted = false
        if (value.singleOrNull()?.isDigit() == true) numberKey(value) else literal(value)
    }

    fun hideKeyboard() { service.requestHideSelf(0) }

    // Text editing panel

    /** The field's selection as the last update gave it (start, end). */
    var fieldSelection by mutableStateOf(-1 to -1); private set
    val hasSelection get() = fieldSelection.first >= 0 && fieldSelection.first != fieldSelection.second
    /** 选择 on: the caret keys extend the selection from where it was turned on. */
    var selecting by mutableStateOf(false); private set
    private var selectionAnchor = -1

    fun toggleSelecting() {
        if (composing) apply(NativeEngine.confirm())
        selecting = !selecting
        val (start, end) = fieldSelection
        // An existing selection keeps its start fixed; the caret keys move its end.
        selectionAnchor = if (selecting) minOf(start, end) else -1
    }

    /** 全选, 复制, 剪切 (Android only): the field itself acts on its whole
     *  selection, so nothing is lost the way a keyboard's partial read is on iOS. */
    fun selectAll() {
        if (composing) apply(NativeEngine.confirm())
        service.currentInputConnection?.performContextMenuAction(android.R.id.selectAll)
        selecting = true
        selectionAnchor = 0
    }

    fun copySelection() {
        if (!hasSelection || editorField.password) return
        service.currentInputConnection?.performContextMenuAction(android.R.id.copy)
        showNotice("已复制")
    }

    fun cutSelection() {
        if (!hasSelection || editorField.password) return
        service.currentInputConnection?.performContextMenuAction(android.R.id.cut)
        selecting = false
        selectionAnchor = -1
    }

    fun moveCaret(keyCode: Int) {
        if (composing) apply(NativeEngine.confirm())
        if (selecting) {
            // Shift held: the field extends the selection, as with a hardware keyboard.
            val connection = service.currentInputConnection ?: return
            val time = android.os.SystemClock.uptimeMillis()
            val meta = KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
            connection.sendKeyEvent(KeyEvent(time, time, KeyEvent.ACTION_DOWN, keyCode, 0, meta))
            connection.sendKeyEvent(KeyEvent(time, time, KeyEvent.ACTION_UP, keyCode, 0, meta))
            return
        }
        service.sendDownUpKeyEvents(keyCode)
    }

    /** 行首, 行尾, 前一词, 后一词: steps planned on the text around the caret,
     *  as KeyboardEditCommands does; a selection collapses to its right edge. */
    fun editStep(action: EditStep) {
        if (editorField.password) return
        if (composing) apply(NativeEngine.confirm())
        val connection = service.currentInputConnection ?: return
        val extracted = connection.getExtractedText(android.view.inputmethod.ExtractedTextRequest(), 0)
        val selected = connection.getSelectedText(0)?.toString().orEmpty()
        val before = connection.getTextBeforeCursor(2000, 0)?.toString().orEmpty() + selected
        val after = connection.getTextAfterCursor(2000, 0)?.toString().orEmpty()
        val steps = when (action) {
            EditStep.LineStart -> -EditSteps.lineStart(before)
            EditStep.LineEnd -> EditSteps.lineEnd(after)
            EditStep.WordLeft -> -EditSteps.wordLeft(before)
            EditStep.WordRight -> EditSteps.wordRight(after)
        }
        if (selecting) {
            // The end away from the anchor moves; the text around it is the field's.
            val text = extracted?.text?.toString()
            val (start, end) = fieldSelection
            if (text == null || extracted.startOffset != 0 || selectionAnchor < 0) {
                repeat(kotlin.math.abs(steps)) { moveCaret(if (steps < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT) }
                return
            }
            val focus = (if (start == selectionAnchor) end else start).coerceIn(0, text.length)
            val head = text.substring(0, focus)
            val tail = text.substring(focus)
            val move = when (action) {
                EditStep.LineStart -> -EditSteps.lineStart(head)
                EditStep.LineEnd -> EditSteps.lineEnd(tail)
                EditStep.WordLeft -> -EditSteps.wordLeft(head)
                EditStep.WordRight -> EditSteps.wordRight(tail)
            }
            connection.setSelection(selectionAnchor, (focus + move).coerceIn(0, text.length))
            return
        }
        if (extracted != null) {
            val caret = extracted.startOffset + maxOf(extracted.selectionStart, extracted.selectionEnd) + steps
            connection.setSelection(caret, caret)
        } else repeat(kotlin.math.abs(steps)) {
            service.sendDownUpKeyEvents(if (steps < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT)
        }
    }

    /** 粘贴: the clipboard's text in place of any selection. */
    fun paste() {
        val manager = service.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val text = runCatching { manager.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(service)?.toString() }.getOrNull()
        if (text.isNullOrEmpty()) return
        if (ready && composing) apply(NativeEngine.confirm())
        commit(text)
        updateLeftContext()
    }

    fun newline() = insertLineBreak()

    // Feedback

    private val keyFeedback = KeyFeedback(service)

    /** Key down: the key sound and a tap as strong as the 振动 setting. */
    fun feedback(sound: KeySound = KeySound.Standard, light: Boolean = false) {
        keyFeedback.play(
            sound = sound,
            style = when {
                light -> HapticStyle.CursorTick
                sound == KeySound.Standard -> HapticStyle.Letter
                else -> HapticStyle.Utility
            },
            soundEnabled = prefs.keySound,
            soundScheme = prefs.keySoundScheme,
            hapticIntensity = prefs.haptic,
            hapticPreset = prefs.hapticPreset,
        )
    }

    fun previewSoundScheme(scheme: KeySoundScheme) = keyFeedback.playSoundSample(scheme)
    fun previewHapticPreset(preset: HapticPreset) = keyFeedback.playHapticSample(preset, prefs.haptic)

    // Fields

    private fun adaptToField() {
        if (!active || !ready) return
        if ((editorField.address || editorField.password) && !state.english) {
            command("toggleEnglish")
            temporaryEnglish = state.english
        }
        if (editorField.numeric) open(Panel.Numbers)
    }

    private fun restoreFieldLanguage() {
        if (temporaryEnglish && ready && state.english) command("toggleEnglish")
        temporaryEnglish = false
    }

    /** A new field, or the keyboard shown again. */
    fun startInput(restarting: Boolean) {
        pairs.clear()
        clearSelection()
        val nextField = EditorField(service.currentInputEditorInfo)
        if (restarting && active && editorField == nextField) {
            refreshSelection()
            assistance.reset()
            updateLeftContext()
            return
        }
        restoreFieldLanguage()
        active = true
        assistance.reset()
        originalSelection = null
        editorField = nextField
        syncFieldPrivacy()
        service.currentInputConnection?.finishComposingText()
        // What the app changed since the keyboard last showed.
        prefs.reload()
        if (editorField.privateInput || !prefs.clipboardHistory) {
            consumeOffer()
            clipboardEntries = emptyList()
        }
        val wantedLanguage = prefs.openingLanguage
        val wantedLayout = ChineseLayout.of(prefs.layout)
        if (wantedLanguage != language || wantedLayout != layout) { language = wantedLanguage; layout = wantedLayout; modeChanged(persist = false) }
        pushPreferences()
        // The 双拼 scheme may have changed in the app.
        refreshKeyInfo()
        panel = Panel.Keyboard
        shifted = false; capsLocked = false
        discardLineUndo()
        glideCommit = null
        returnAction = actionTitle(service.currentInputEditorInfo)
        if (ready) apply(NativeEngine.startInput()) else state = EngineState.empty
        catalogs = null
        adaptToField()
        refreshSelection()
        updateLeftContext()
        updateEnglishAutoShift()
    }

    /** The keyboard hides: keep what is composed as typed. */
    fun finishInput() {
        clearSelection()
        originalSelection = null
        pairs.clear()
        active = false
        assistance.reset()
        if (ready && composing) apply(NativeEngine.confirm())
        service.currentInputConnection?.finishComposingText()
        restoreFieldLanguage()
        if (ready) {
            NativeEngine.call("flushCalibration", 0, "")
            NativeEngine.call("releaseInactiveResources", 0, "")
        }
    }

    private fun modeChanged(persist: Boolean = true) {
        assistance.reset()
        if (persist) {
            prefs.language = language.code
            prefs.layout = layout.code
        }
        catalogs = null
        shifted = false; capsLocked = false
        if (ready) { apply(NativeEngine.setMode(language.code, if (language == InputLanguage.Chinese) layout.code else 0)); refreshKeyInfo() }
    }

    private fun refreshKeyInfo() {
        if (!ready) return
        val options = JSONObject().put("swipes", JSONObject(prefs.customSwipeSymbols)).put("address", editorField.address)
        val info = JSONObject(NativeEngine.call("keyInfo", 0, options.toString()))
        swipes = info.optJSONObject("swipes").stringMap()
        holds = info.optJSONObject("holds").listMap()
        layoutKeys = LayoutKeys.parse(info.optJSONObject("keys"))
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
    private fun command(name: String, text: String) { call { NativeEngine.call(name, 0, text) } }

    private inline fun call(body: () -> String): Unit? {
        if (!ready) return null
        if (!DiagnosticLog.active) { apply(body()); return Unit }
        // Key to the edit applied (iOS typeToMarked), and to the frame that
        // shows the candidates (inputToCandidateInteractive).
        val started = System.nanoTime()
        apply(body())
        DiagnosticLog.stage("typeToMarked", (System.nanoTime() - started) / 1e6)
        if (state.candidates.isNotEmpty()) android.view.Choreographer.getInstance().postFrameCallback {
            DiagnosticLog.stage("inputToCandidateInteractive", (System.nanoTime() - started) / 1e6)
        }
        return Unit
    }

    private fun commit(text: String) { discardLineUndo(); service.currentInputConnection?.commitText(text, 1) }

    private fun recordClip(offer: Boolean = false) {
        if (!active || !prefs.clipboardHistory || editorField.privateInput) return
        val manager = service.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        // Copies a password manager marks sensitive are neither offered nor
        // kept, as iOS skips concealed pasteboard types.
        val sensitive = runCatching { manager.primaryClipDescription?.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true }.getOrDefault(false)
        if (sensitive) return
        val text = runCatching { manager.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(service)?.toString() }.getOrNull()
        if (text.isNullOrBlank()) return
        clipboard.add(text)
        if (panel == Panel.Clipboard) clipboardEntries = clipboard.entries()
        if (offer && ClipboardStore.accepts(text)) {
            clipboardOffer = text
            main.removeCallbacks(expireOffer)
            main.postDelayed(expireOffer, 10_000)
        }
    }

    private fun apply(json: String) {
        val parsed = EngineState.parse(json)
        val next = if (glideCommit != null && !applyingGlide) parsed.copy(edits = glidePunctuationEdits(parsed.edits)) else parsed
        // Anything else typed ends the glide's after-effects.
        if (!applyingGlide && (next.edits.isNotEmpty() || next.composing)) glideCommit = null
        if (next.edits.isNotEmpty() || next.composing) discardLineUndo()
        if (next.composing || next.language != state.language ||
            next.edits.any { it !is Edit.Insert || it.text != " " }) assistance.reset()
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
        if (next.composing && next.preedit.isNotEmpty()) {
            connection?.setComposingText(next.preedit, 1)
            // setComposingText can only put the caret at either end; inside goes by setSelection.
            if (next.caret != null && composingStart >= 0 && next.edits.isEmpty())
                connection?.setSelection(composingStart + next.caret, composingStart + next.caret)
        } else if (state.composing || next.edits.isNotEmpty()) connection?.finishComposingText()
        connection?.endBatchEdit()
        val languageChanged = next.language != state.language
        // A new list invalidates the long-press bubble, as iOS's token generation does.
        if (next.candidates != state.candidates) forgetPrompt = null
        if (next.composing || next.edits.isNotEmpty() || languageChanged) clearSelection()
        if (!next.composing || languageChanged || next.edits.isNotEmpty()) originalSelection = null
        state = next
        if (languageChanged) {
            refreshKeyInfo(); shifted = false; capsLocked = false
            catalogs = null
            refreshSelection()
            languageFlash = when (next.language) {
                "japanese" -> "日本語"
                "english" -> "English"
                "korean" -> "한국어"
                else -> if (next.traditional) "繁體中文" else "简体中文"
            }
            main.removeCallbacks(endFlash); main.postDelayed(endFlash, 800)
        }
        // Typing clears the name at once, so it never sits over 变换 or 确认.
        if (next.composing && languageFlash != null) { main.removeCallbacks(endFlash); languageFlash = null }
        if (next.edits.isNotEmpty()) {
            val ownDeletion = next.edits.any { it is Edit.Delete }
            updateLeftContext(ownDeletion = ownDeletion)
            updateEnglishAutoShift()
        }
        if (languageChanged) updateEnglishAutoShift()
        if (next.edits.isEmpty() && (languageChanged || next.composing || next.suppressEnglish)) refreshAssistance()
        // The grid follows candidates the engine publishes later (after 缩短, say).
        if (panel == Panel.Candidates) {
            if (!next.composing) {
                NativeEngine.call("setExpanded", 0, "")
                panel = Panel.Keyboard
            } else if (!next.stale) loadExpanded()
        }
    }

    /** Auto-shifts at sentence start in English mode when enabled. */
    private fun updateEnglishAutoShift() {
        if (!active || !editorField.assists || !state.english || !prefs.englishAutoCapitalize || capsLocked || composing) return
        val before = service.currentInputConnection?.getTextBeforeCursor(64, 0)?.toString() ?: return
        shifted = editorField.capitalize(before)
    }

    /** The text around the caret, outside the composition, for ranking,
     *  next-word suggestions, and sent-message first-sentence context. */
    private fun updateLeftContext(ownDeletion: Boolean = false) {
        refreshAssistance()
        if (!active || !ready || composing) return
        if (editorField.privateInput) {
            NativeEngine.setLeftContext("")
            return
        }
        val connection = service.currentInputConnection
        val before = connection?.getTextBeforeCursor(64, 0)?.toString() ?: ""
        val after = connection?.getTextAfterCursor(64, 0)?.toString() ?: ""
        val info = service.currentInputEditorInfo
        val doc = "${info?.packageName.orEmpty()}:${info?.fieldId ?: 0}"
        val payload = JSONObject()
            .put("doc", doc)
            .put("before", before)
            .put("after", after)
            .put("ownDeletion", ownDeletion)
            .toString()
        NativeEngine.call("observeDocument", 0, payload)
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
    (0 until list.length()).mapNotNull { i -> Candidate.parse(list.getJSONObject(i), i) }
}.orEmpty()

private val GLIDE_PUNCTUATION = setOf(".", ",", "!", "?", ";", ":", ")", "]", "}", "”", "’", "»")

/** A glided word after a word or punctuation gets a space first; one after
 *  a space, an opening bracket or quote, or at the start does not. */
internal fun glideNeedsLeadingSpace(text: String): Boolean {
    val last = text.lastOrNull() ?: return false
    // A straight quote opens after a space or at the start and closes after
    // a word: "|word but "hi" |word.
    if (last == '"' || last == '\'') {
        val previous = text.dropLast(1).lastOrNull() ?: return false
        return !previous.isWhitespace() && previous !in "([{"
    }
    return !last.isWhitespace() && last !in "([{<“‘«¿¡/@#-–—_"
}

/** The space a suggested or glided word takes, given the character after
 *  the caret: none before a space already there, or before punctuation
 *  that follows a word ("hello." rather than "hello ."). */
internal fun autoSpace(next: Char?): String {
    if (next == null) return " "
    return if (next.isWhitespace() || next in ".,!?;:)]}”’»」』）\"'") "" else " "
}
