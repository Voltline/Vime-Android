package com.voltline.vime.engine

import android.content.Context
import android.os.SystemClock
import com.voltline.vime.diagnostics.DiagnosticLog
import java.io.File

/** The keyboard engine's JNI functions, called on the main thread. Each String
 *  result is a JSON engine state.
 *
 *  Two libraries implement them with the same symbols:
 *  - libVimeNative.so, the C++ engine from Vime-Engine (Native/host/android.cpp),
 *    reading `native.vdict` from the resource folder;
 *  - libVimeEngine.so, the older engine built from Vime's Swift sources
 *    (engine/Sources/VimeEngineJNI).
 *  A process loads one of them, chosen once when this object is first used
 *  (`vime.nativeEngine`, iOS KeyboardPreferences.nativeEngine). Changing the
 *  setting takes effect in the next process. As on iOS the keyboard never
 *  switches by itself: only a missing dictionary, or one that failed to open
 *  in an earlier process, lands on the older engine, and the log says so. */
object NativeEngine {
    enum class Kind(val tag: String) { Native("native"), Legacy("legacy") }

    /** Set by VimeApplication before any activity, service or test runs. */
    @Volatile var appContext: Context? = null

    const val DICTIONARY = "native.vdict"
    /** Settings that stay on this device: not in .vimebackup nor Android's
     *  own backup (vime.nativeEngine, vime.diagnosticLog). */
    const val DEVICE_LOCAL = "device_local"

    /** Why the native engine is not used though it is turned on, or null:
     *  `missing_dictionary` or `open_failed` as on iOS, or `missing_library`
     *  for an APK built without libVimeNative.so. */
    var fallbackReason: String? = null
        private set

    /** The engine this process runs. */
    val kind: Kind

    init {
        System.loadLibrary("c++_shared")
        var chosen = choose()
        // A build without libVimeNative.so: nothing is bound yet, so the
        // older library can still be loaded.
        if (chosen == Kind.Native && runCatching { System.loadLibrary("VimeNative") }.isFailure) {
            fallbackReason = "missing_library"
            chosen = Kind.Legacy
        }
        if (chosen == Kind.Legacy) System.loadLibrary("VimeEngine")
        kind = chosen
    }

    private fun choose(): Kind {
        val context = appContext ?: return Kind.Legacy
        val store = context.getSharedPreferences(DEVICE_LOCAL, Context.MODE_PRIVATE)
        if (!store.getBoolean("vime.nativeEngine", true)) return Kind.Legacy
        val bundled = runCatching { context.assets.list("engine").orEmpty().contains(DICTIONARY) }.getOrDefault(false)
        fallbackReason = when {
            !bundled -> "missing_dictionary"
            failedVersion(context).let { it != null && it == bundledVersion(context) } -> "open_failed"
            else -> return Kind.Native
        }
        return Kind.Legacy
    }

    private fun failedMarker(context: Context) = File(context.filesDir, "native-engine-failed")
    private fun failedVersion(context: Context) = runCatching { failedMarker(context).readText().trim() }.getOrNull()
    private fun bundledVersion(context: Context) =
        runCatching { context.assets.open("engine/VERSION").bufferedReader().use { it.readText().trim() } }.getOrNull()

    /** Opens the engine over `resources` (EngineData's folder), with personal
     *  data in `data` and the dictionary check's cache beside `cache`. When the
     *  native engine cannot open its dictionary, the failure is remembered
     *  for this dictionary version and the process ends, so the next one
     *  starts on the older engine: one process cannot hold both libraries. */
    fun open(context: Context, data: String, resources: String, cache: String): Boolean {
        val started = SystemClock.elapsedRealtimeNanos()
        val ok = start(data, resources, if (kind == Kind.Native) "$cache-native" else cache)
        var fields = DiagnosticLog.memory() + ("ms" to (SystemClock.elapsedRealtimeNanos() - started) / 1e6)
        if (kind == Kind.Native) fields = fields + ("dictionaryMiB" to File(resources, DICTIONARY).length() / 1_048_576.0)
        val tags = mapOf("engine" to kind.tag)
        if (ok) {
            DiagnosticLog.record(DiagnosticLog.Event.EngineOpened, fields, tags)
        } else {
            DiagnosticLog.record(DiagnosticLog.Event.EngineOpenFailed, fields, tags)
            if (kind == Kind.Native) {
                DiagnosticLog.record(DiagnosticLog.Event.EngineFallback, tags = mapOf("reason" to "open_failed"))
                DiagnosticLog.flush()
                bundledVersion(context)?.let { runCatching { failedMarker(context).writeText(it) } }
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
        return ok
    }

    /** States the engine publishes outside a call (background candidates,
     *  commits that finish later), on the main thread. */
    var listener: ((String) -> Unit)? = null

    @JvmStatic fun onUpdate(state: String) { listener?.invoke(state) }

    /** Times one command for the diagnostic log: its name only, never its text. */
    private inline fun timed(name: String, body: () -> String): String {
        if (!DiagnosticLog.active) return body()
        val started = SystemClock.elapsedRealtimeNanos()
        val result = body()
        DiagnosticLog.nativeCommand(name, (SystemClock.elapsedRealtimeNanos() - started) / 1e6, status(result))
        return result
    }

    /** The host's non-zero `status`, read without parsing the whole frame. */
    private fun status(frame: String): Int? {
        val at = frame.indexOf("\"status\":")
        if (at < 0) return null
        var i = at + 9
        while (i < frame.length && frame[i] == ' ') i++
        var end = i
        while (end < frame.length && (frame[end].isDigit() || (end == i && frame[end] == '-'))) end++
        return frame.substring(i, end).toIntOrNull()?.takeIf { it != 0 }
    }

    // The JNI symbols keep their Java names; Kotlin callers go through the
    // timed functions below.
    @JvmStatic @JvmName("start") private external fun nativeStart(data: String, resources: String, cache: String): Boolean
    @JvmStatic @JvmName("setMode") private external fun nativeSetMode(language: Int, layout: Int): String
    @JvmStatic @JvmName("startInput") private external fun nativeStartInput(): String
    @JvmStatic @JvmName("hostChanged") private external fun nativeHostChanged(left: String): String
    @JvmStatic @JvmName("setLeftContext") private external fun nativeSetLeftContext(left: String)
    @JvmStatic @JvmName("type") private external fun nativeType(text: String): String
    @JvmStatic @JvmName("insertLiteral") private external fun nativeInsertLiteral(text: String): String
    @JvmStatic @JvmName("backspace") private external fun nativeBackspace(): String
    @JvmStatic @JvmName("space") private external fun nativeSpace(): String
    @JvmStatic @JvmName("enter") private external fun nativeEnter(): String
    @JvmStatic @JvmName("confirm") private external fun nativeConfirm(): String
    @JvmStatic @JvmName("select") private external fun nativeSelect(index: Int): String
    @JvmStatic @JvmName("chooseSyllable") private external fun nativeChooseSyllable(syllable: String): String
    @JvmStatic @JvmName("kana") private external fun nativeKana(key: Int, flick: Int): String
    @JvmStatic @JvmName("kanaModifier") private external fun nativeKanaModifier(): String
    @JvmStatic @JvmName("kanaPunctuation") private external fun nativeKanaPunctuation(flick: Int): String
    @JvmStatic @JvmName("call") private external fun nativeCall(name: String, value: Int, text: String): String

    @JvmName("timedStart") fun start(data: String, resources: String, cache: String): Boolean = nativeStart(data, resources, cache)
    @JvmName("timedSetMode") fun setMode(language: Int, layout: Int) = timed("setMode") { nativeSetMode(language, layout) }
    @JvmName("timedStartInput") fun startInput() = timed("startInput") { nativeStartInput() }
    @JvmName("timedHostChanged") fun hostChanged(left: String) = timed("hostChanged") { nativeHostChanged(left) }
    @JvmName("timedSetLeftContext") fun setLeftContext(left: String) { timed("setLeftContext") { nativeSetLeftContext(left); "" } }
    @JvmName("timedType") fun type(text: String) = timed("type") { nativeType(text) }
    @JvmName("timedInsertLiteral") fun insertLiteral(text: String) = timed("insertLiteral") { nativeInsertLiteral(text) }
    @JvmName("timedBackspace") fun backspace() = timed("backspace") { nativeBackspace() }
    @JvmName("timedSpace") fun space() = timed("space") { nativeSpace() }
    @JvmName("timedEnter") fun enter() = timed("enter") { nativeEnter() }
    @JvmName("timedConfirm") fun confirm() = timed("confirm") { nativeConfirm() }
    @JvmName("timedSelect") fun select(index: Int) = timed("select") { nativeSelect(index) }
    @JvmName("timedChooseSyllable") fun chooseSyllable(syllable: String) = timed("chooseSyllable") { nativeChooseSyllable(syllable) }
    @JvmName("timedKana") fun kana(key: Int, flick: Int) = timed("kana") { nativeKana(key, flick) }
    @JvmName("timedKanaModifier") fun kanaModifier() = timed("kanaModifier") { nativeKanaModifier() }
    @JvmName("timedKanaPunctuation") fun kanaPunctuation(flick: Int) = timed("kanaPunctuation") { nativeKanaPunctuation(flick) }
    /** The other controls by name (Native/host/android.cpp, CInterface.swift):
     *  the name is a fixed command, never typed text. */
    @JvmName("timedCall") fun call(name: String, value: Int, text: String) = timed(name) { nativeCall(name, value, text) }
}
