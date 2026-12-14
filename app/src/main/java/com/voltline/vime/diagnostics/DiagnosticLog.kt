package com.voltline.vime.diagnostics

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.Debug
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import com.voltline.vime.BuildConfig
import com.voltline.vime.engine.NativeEngine
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.TreeMap
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** The diagnostic log testers export and share by hand, in the format of iOS
 *  KeyboardDiagnosticLog (Vime-Engine Sources/VimeCore/Diagnostics) so both
 *  platforms' logs merge: JSON Lines, `format` vime_diagnostic_log, schema 1,
 *  line types header / event / sample / timing, the same event names.
 *
 *  It records what the keyboard did and what it cost (timings, memory, CPU,
 *  engine commands, errors), never what was typed. Callers pass fixed names
 *  and numbers only: no text, no candidates, no field contents. Nothing
 *  leaves the device unless the user shares it.
 *
 *  On unless `vime.diagnosticLog` is off. Lines are buffered in memory and
 *  appended on a background thread. The app and the keyboard share one
 *  process on Android, so one log covers both; `process` names whichever
 *  started it. */
object DiagnosticLog {
    enum class Process(val raw: String) { Keyboard("keyboard"), App("app") }

    /** Closed set, so nothing typed can become an event name. */
    enum class Event(val raw: String) {
        ProcessStarted("process_started"),
        ViewDidLoad("view_did_load"), ViewWillAppear("view_will_appear"),
        ViewDidAppear("view_did_appear"), ViewWillDisappear("view_will_disappear"),
        ViewDidDisappear("view_did_disappear"),
        MemoryWarning("memory_warning"), MemoryPressureHandled("memory_pressure_handled"),
        PreviousProcessEndedWhileVisible("previous_process_ended_while_visible"),
        EngineOpened("engine_opened"), EngineOpenFailed("engine_open_failed"),
        EngineFallback("engine_fallback"),
        SessionCreated("session_created"), SessionSwitched("session_switched"),
        LanguageSwitched("language_switched"), LayoutChanged("layout_changed"),
        NativeCommandFailed("native_command_failed"),
        ModelLoaded("model_loaded"), ModelReleased("model_released"),
        FullAccessChanged("full_access_changed"),
        LogStarted("log_started"),
    }

    /** Kept across all files: the oldest go first. */
    const val TOTAL_LIMIT = 64 * 1_048_576
    /** A file this large is closed and a new part begins. */
    const val FILE_LIMIT = 4 * 1_048_576

    fun directory(context: Context) = File(context.filesDir, "diagnostics")

    @Volatile private var shared: Log? = null
    private val lock = Any()

    val active: Boolean get() = shared != null

    // MARK: Entry points (no-ops while the log is off)

    /** Starts the log for this process if the setting is on. Safe to call more than once. */
    fun start(context: Context, process: Process, header: Map<String, Any> = emptyMap()): Unit = synchronized(lock) {
        if (shared != null) return
        val app = context.applicationContext
        if (!app.getSharedPreferences(NativeEngine.DEVICE_LOCAL, Context.MODE_PRIVATE).getBoolean("vime.diagnosticLog", true)) return
        shared = Log(app, process, header)
    }

    /** Stops the log at once (the setting was turned off). */
    fun stop() {
        val log = synchronized(lock) { shared.also { shared = null } }
        log?.close()
    }

    fun record(event: Event, fields: Map<String, Double> = emptyMap(), tags: Map<String, String> = emptyMap()) {
        shared?.append(mapOf("t" to "event", "name" to event.raw), fields, tags)
    }

    /** Counts an occurrence under a fixed name (e.g. "select.composition.index.0"),
     *  summed per window. Never pass text the user typed or chose. */
    fun count(name: String, by: Int = 1) { shared?.addCounter(name, by) }

    /** One timed stage (iOS KeyboardPerformance.Stage names). */
    fun stage(name: String, milliseconds: Double) { shared?.addStage(name, milliseconds) }

    /** The keyboard became visible or hidden: samples run faster while shown. */
    fun setVisible(visible: Boolean) { shared?.updateVisibility(visible) }

    /** One native host command and how long it took; `status` is the host's
     *  non-zero status when it failed. The name is the command, never its text. */
    fun nativeCommand(name: String, milliseconds: Double, status: Int? = null) {
        val log = shared ?: return
        log.addCommand(name, milliseconds, status != null)
        if (status != null) log.append(mapOf("t" to "event", "name" to Event.NativeCommandFailed.raw),
            mapOf("status" to status.toDouble()), mapOf("command" to name))
    }

    /** Writes what is buffered now (the keyboard is going away). */
    fun flush() { shared?.flushNow() }

    // MARK: Files for export

    /** Every log file, oldest first, with the newest buffered lines written. */
    fun files(context: Context): List<File> {
        flush()
        return directory(context).listFiles().orEmpty()
            .filter { (it.extension == "jsonl" || it.extension == "json") && !it.name.startsWith("visible-") }
            .sortedBy { it.name }
    }

    fun totalSize(context: Context) = files(context).sumOf { it.length() }

    /** Deletes every file but the one this process is writing, which restarts. */
    fun clear(context: Context) {
        val current = shared?.file
        for (file in files(context)) if (file != current) file.delete()
        shared?.truncate()
    }

    /** The whole folder as one zip in the cache, for the share sheet. */
    fun export(context: Context): File {
        val files = files(context)
        val out = File(context.cacheDir, "diagnostics").apply { deleteRecursively(); mkdirs() }
        val zip = File(out, "Vime-diagnostics-${stamp(Date(), "yyyyMMdd-HHmmss", local = true)}.zip")
        ZipOutputStream(FileOutputStream(zip)).use { stream ->
            for (file in files) {
                stream.putNextEntry(ZipEntry(file.name))
                file.inputStream().use { it.copyTo(stream) }
                stream.closeEntry()
            }
        }
        return zip
    }

    // MARK: Measurements

    /** Memory as the system counts it for this process, cheap enough for events. */
    fun memory(): Map<String, Double> {
        val result = TreeMap<String, Double>()
        val runtime = Runtime.getRuntime()
        result["javaHeapMiB"] = (runtime.totalMemory() - runtime.freeMemory()) / MIB
        result["javaHeapMaxMiB"] = runtime.maxMemory() / MIB
        result["nativeHeapMiB"] = Debug.getNativeHeapAllocatedSize() / MIB
        result["pssMiB"] = Debug.getPss() / 1024.0
        context()?.let { context ->
            val info = ActivityManager.MemoryInfo()
            (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.getMemoryInfo(info)
            result["availableMiB"] = info.availMem / MIB
            result["lowMemory"] = if (info.lowMemory) 1.0 else 0.0
        }
        return result
    }

    /** The full breakdown (Debug.MemoryInfo), for the periodic samples. */
    private fun detailedMemory(): Map<String, Double> {
        val result = TreeMap(memory())
        val info = Debug.MemoryInfo()
        Debug.getMemoryInfo(info)
        for ((key, value) in info.memoryStats) {
            val name = key.removePrefix("summary.").split('-', '.')
                .mapIndexed { i, part -> if (i == 0) part else part.replaceFirstChar(Char::uppercaseChar) }.joinToString("")
            value.toDoubleOrNull()?.let { result["${name}MiB"] = it / 1024.0 }
        }
        return result
    }

    private val ticks = runCatching { Os.sysconf(OsConstants._SC_CLK_TCK).toDouble() }.getOrDefault(100.0)

    /** User and system CPU seconds of this process (/proc/self/stat). */
    private fun cpu(): Pair<Double, Double>? = runCatching {
        val stat = File("/proc/self/stat").readText()
        val fields = stat.substring(stat.lastIndexOf(')') + 2).split(' ')
        fields[11].toDouble() / ticks to fields[12].toDouble() / ticks
    }.getOrNull()

    private fun thermal(): Double? {
        val power = context()?.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return null
        return if (Build.VERSION.SDK_INT >= 29) power.currentThermalStatus.toDouble() else null
    }

    private fun context(): Context? = shared?.context ?: NativeEngine.appContext

    private const val MIB = 1_048_576.0

    private fun stamp(date: Date, format: String, local: Boolean = false): String =
        SimpleDateFormat(format, Locale.US).apply { if (!local) timeZone = TimeZone.getTimeZone("UTC") }.format(date)

    // MARK: Implementation

    private class Stat {
        var count = 0; var failures = 0; var sum = 0.0; var maximum = 0.0
        val tail = ArrayDeque<Double>()
        fun add(value: Double) {
            count++; sum += value; maximum = maxOf(maximum, value)
            if (tail.size == 512) tail.removeFirst()
            tail.addLast(value)
        }
        fun summary(): Map<String, Double> {
            val sorted = tail.sorted()
            fun percentile(p: Double) = if (sorted.isEmpty()) 0.0 else sorted[minOf(sorted.size - 1, ((sorted.size - 1) * p).toInt())]
            return sortedMapOf("count" to count.toDouble(), "failures" to failures.toDouble(),
                "meanMs" to if (count == 0) 0.0 else sum / count, "p50Ms" to percentile(0.5), "p95Ms" to percentile(0.95),
                "p99Ms" to percentile(0.99), "maxMs" to maximum, "meanCandidates" to 0.0)
        }
    }

    /** iOS KeyboardPerformance's window: every call's count, mean and maximum,
     *  and the p95 of the last 256. */
    private class Window {
        var count = 0L; var sum = 0.0; var maximum = 0.0
        val tail = ArrayDeque<Double>()
        fun add(value: Double) {
            count++; sum += value; maximum = maxOf(maximum, value)
            if (tail.size == 256) tail.removeFirst()
            tail.addLast(value)
        }
    }

    private class Log(val context: Context, val process: Process, header: Map<String, Any>) {
        private val directory = directory(context)
        private val thread = HandlerThread("vime-diagnostic-log", android.os.Process.THREAD_PRIORITY_BACKGROUND).apply { start() }
        private val handler = Handler(thread.looper)
        private val started = SystemClock.elapsedRealtime()
        private val startedDate = Date()
        private val pid = android.os.Process.myPid()
        private var part = 0
        @Volatile var file: File = File(directory, name(0))
        private var stream: FileOutputStream? = null
        private var written = 0L
        private val buffer = ArrayList<ByteArray>()
        private val counters = HashMap<String, Int>()
        private val commands = HashMap<String, Stat>()
        private val stages = HashMap<String, Window>()
        private val stageTotals = HashMap<String, Long>()
        private var visible = false
        private var lastFlush = 0.0
        private var lastSample = -100.0
        private var lastCPU: Pair<Double, Double>? = null
        private val marker = File(directory, "visible-${process.raw}.json")
        private val tick = object : Runnable {
            override fun run() { tick(); handler.postDelayed(this, 1000) }
        }

        init {
            directory.mkdirs()
            trim()
            append(TreeMap(environment()).apply { putAll(header); put("t", "header") })
            // The last process left the keyboard visible: the system ended it
            // (most often for memory) without a disappear.
            runCatching {
                val last = JSONObject(marker.readText())
                if (last.optInt("pid") != pid) {
                    val fields = last.keys().asSequence().mapNotNull { key ->
                        (last.get(key) as? Number)?.let { key to it.toDouble() } }.toMap()
                    append(mapOf("t" to "event", "name" to Event.PreviousProcessEndedWhileVisible.raw), fields)
                }
                marker.delete()
            }
            append(mapOf("t" to "event", "name" to Event.LogStarted.raw))
            handler.postDelayed(tick, 1000)
        }

        private fun name(part: Int) = "${stamp(startedDate, "yyyyMMdd-HHmmss")}-${process.raw}-$pid-$part.jsonl"

        private fun seconds() = (SystemClock.elapsedRealtime() - started) / 1000.0

        /** Device and build facts, the settings that change how typing works,
         *  and why earlier processes ended. */
        private fun environment(): Map<String, Any> {
            val store = context.getSharedPreferences("keyboard", Context.MODE_PRIVATE)
            val layouts = listOf("fullPinyin", "nineKey", "shuangpin", "bopomofo", "cangjie", "quick", "wubi", "jyutping")
            val languages = listOf("chinese", "japanese", "korean")
            val settings = sortedMapOf<String, Any>(
                "nativeEngine" to context.getSharedPreferences(NativeEngine.DEVICE_LOCAL, Context.MODE_PRIVATE).getBoolean("vime.nativeEngine", true),
                "engine" to NativeEngine.kind.tag,
                "inputLanguage" to (languages.getOrNull(store.getInt("language", 1)) ?: "japanese"),
                "japanese" to store.getBoolean("japaneseInputEnabled", true),
                "chinese" to store.getBoolean("chineseInputEnabled", true),
                "korean" to store.getBoolean("koreanInputEnabled", false),
                "chineseLayout" to (layouts.getOrNull(store.getInt("layout", 0)) ?: "fullPinyin"),
                "shuangpinScheme" to (store.getString("vime.shuangpinScheme", null) ?: "flypy"),
                "kanaLayout" to store.getBoolean("kanaLayout", false),
                "koreanTenKey" to store.getBoolean("koreanTenKey", false),
                "candidateRanking" to if (store.getBoolean("japaneseRanking", true)) "languageModel" else "engine",
                "phraseSuggestions" to store.getBoolean("vime.phraseSuggestions", true),
                "chineseLanguageModel" to store.getBoolean("vime.chineseLanguageModel", true),
                "traditionalChinese" to store.getBoolean("vime.traditionalChinese", false),
                "liveConversion" to store.getBoolean("vime.liveConversion", false),
                "glideTyping" to store.getBoolean("glideTyping", false),
                "englishCompletion" to store.getBoolean("englishCompletion", true),
                "heightFactor" to store.getFloat("keyboardHeightScale", 1f).toDouble(),
            )
            NativeEngine.fallbackReason?.let { settings["engineFallback"] = it }
            val activity = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val memory = ActivityManager.MemoryInfo().also(activity::getMemoryInfo)
            val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            val emulator = Build.FINGERPRINT.contains("generic") || Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish")
            val result = sortedMapOf<String, Any>(
                "format" to "vime_diagnostic_log", "schema" to 1, "process" to process.raw, "platform" to "android",
                "bundle" to context.packageName, "version" to BuildConfig.VERSION_NAME, "build" to BuildConfig.VERSION_CODE.toString(),
                "os" to "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})", "securityPatch" to Build.VERSION.SECURITY_PATCH,
                "machine" to "${Build.MANUFACTURER} ${Build.MODEL}", "device" to Build.DEVICE, "soc" to (if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL else Build.HARDWARE),
                "abi" to Build.SUPPORTED_ABIS.firstOrNull().orEmpty(), "environment" to if (emulator) "emulator" else "device",
                "deviceMemoryMiB" to memory.totalMem / MIB, "memoryClassMiB" to activity.memoryClass,
                "largeMemoryClassMiB" to activity.largeMemoryClass, "lowRamDevice" to activity.isLowRamDevice,
                "cores" to Runtime.getRuntime().availableProcessors(), "lowPower" to power.isPowerSaveMode,
                "startedUTC" to stamp(Date(), "yyyy-MM-dd'T'HH:mm:ss'Z'"), "settings" to JSONObject(settings as Map<*, *>),
            )
            thermal()?.let { result["thermal"] = it }
            previousExits()?.let { result["previousExits"] = it }
            return result
        }

        /** Why earlier processes ended (ApplicationExitInfo), those not yet logged. */
        private fun previousExits(): JSONArray? {
            if (Build.VERSION.SDK_INT < 30) return null
            val activity = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val seen = File(directory, "exits-seen")
            val since = runCatching { seen.readText().trim().toLong() }.getOrDefault(0L)
            val exits = runCatching { activity.getHistoricalProcessExitReasons(context.packageName, 0, 16) }.getOrNull() ?: return null
            val fresh = exits.filter { it.timestamp > since }
            if (fresh.isEmpty()) return null
            runCatching { seen.writeText(fresh.maxOf { it.timestamp }.toString()) }
            return JSONArray(fresh.map { exit ->
                JSONObject(sortedMapOf<String, Any>("reason" to reasonName(exit.reason), "status" to exit.status,
                    "importance" to exit.importance, "pssMiB" to exit.pss / 1024.0, "rssMiB" to exit.rss / 1024.0,
                    "timestampUTC" to stamp(Date(exit.timestamp), "yyyy-MM-dd'T'HH:mm:ss'Z'"),
                    "description" to (exit.description ?: "").take(160)) as Map<*, *>)
            })
        }

        private fun reasonName(reason: Int) = when (reason) {
            ApplicationExitInfo.REASON_ANR -> "anr"
            ApplicationExitInfo.REASON_CRASH -> "crash"
            ApplicationExitInfo.REASON_CRASH_NATIVE -> "crash_native"
            ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "dependency_died"
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "excessive_resource_usage"
            ApplicationExitInfo.REASON_EXIT_SELF -> "exit_self"
            ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "initialization_failure"
            ApplicationExitInfo.REASON_LOW_MEMORY -> "low_memory"
            ApplicationExitInfo.REASON_OTHER -> "other"
            ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "permission_change"
            ApplicationExitInfo.REASON_SIGNALED -> "signaled"
            ApplicationExitInfo.REASON_USER_REQUESTED -> "user_requested"
            ApplicationExitInfo.REASON_USER_STOPPED -> "user_stopped"
            else -> "unknown_$reason"
        }

        /** Keeps the folder under the total limit, oldest files first. */
        private fun trim() {
            val files = directory.listFiles().orEmpty()
                .filter { (it.extension == "jsonl" || it.extension == "json") && !it.name.startsWith("visible-") }
                .sortedBy { it.name }
            var total = files.sumOf { it.length() }
            for (file in files) {
                if (total <= TOTAL_LIMIT - FILE_LIMIT) break
                total -= file.length()
                file.delete()
            }
        }

        fun append(base: Map<String, Any>, fields: Map<String, Double> = emptyMap(), tags: Map<String, String> = emptyMap()) {
            val line = TreeMap<String, Any>(base)
            line["s"] = Math.round(seconds() * 1000) / 1000.0
            for ((key, value) in fields) if (value.isFinite()) line[key] = value
            line.putAll(tags)
            val data = (JSONObject(line as Map<*, *>).toString() + "\n").toByteArray()
            synchronized(this) { buffer.add(data) }
        }

        fun addCounter(name: String, value: Int) = synchronized(this) { counters[name] = (counters[name] ?: 0) + value }

        fun addCommand(name: String, milliseconds: Double, failed: Boolean) = synchronized(this) {
            val stat = commands.getOrPut(name) { Stat() }
            stat.add(milliseconds)
            if (failed) stat.failures++
        }

        fun addStage(name: String, milliseconds: Double) = synchronized(this) {
            stages.getOrPut(name) { Window() }.add(milliseconds)
            stageTotals[name] = (stageTotals[name] ?: 0L) + 1
        }

        fun updateVisibility(shown: Boolean) {
            val changed = synchronized(this) { (visible != shown).also { visible = shown } }
            if (!changed) return
            if (shown) handler.post { writeMarker() }
            else handler.post { marker.delete(); sampleAndFlush() }
        }

        /** Every second while visible, every fifteen while hidden: a memory and
         *  CPU sample; every ten seconds (or on hiding) the timing window. */
        private fun tick() {
            val shown = synchronized(this) { visible }
            val now = seconds()
            if (now - lastSample < (if (shown) 1.0 else 15.0) - 0.05) return
            sample(shown)
            if (shown) writeMarker()
            if (now - lastFlush >= 10) sampleAndFlush(sampled = true)
        }

        private fun sample(shown: Boolean) {
            lastSample = seconds()
            val fields = TreeMap(detailedMemory())
            cpu()?.let { cpu ->
                fields["cpuUser"] = cpu.first
                fields["cpuSystem"] = cpu.second
                lastCPU?.let { fields["cpuDelta"] = (cpu.first - it.first) + (cpu.second - it.second) }
                lastCPU = cpu
            }
            fields["visible"] = if (shown) 1.0 else 0.0
            thermal()?.let { fields["thermal"] = it }
            append(mapOf("t" to "sample"), fields)
        }

        fun sampleAndFlush(sampled: Boolean = false) {
            if (!sampled) sample(synchronized(this) { visible })
            val (window, counted, timing) = synchronized(this) {
                val window = commands.mapValues { JSONObject(it.value.summary() as Map<*, *>) }
                val timing = stages.mapValues { (name, w) ->
                    val sorted = w.tail.sorted()
                    JSONObject(sortedMapOf("windowCount" to w.count.toDouble(), "totalCount" to (stageTotals[name] ?: 0L).toDouble(),
                        "percentileSampleCount" to sorted.size.toDouble(), "meanMs" to w.sum / w.count,
                        "p95TailMs" to sorted[minOf(sorted.size - 1, ((sorted.size - 1) * 0.95).toInt())],
                        "maxMs" to w.maximum) as Map<*, *>)
                }
                val counted = HashMap(counters)
                commands.clear(); counters.clear(); stages.clear()
                Triple(window, counted, timing)
            }
            if (timing.isNotEmpty() || window.isNotEmpty() || counted.isNotEmpty()) {
                append(mapOf("t" to "timing", "from" to lastFlush, "stages" to JSONObject(timing as Map<*, *>),
                    "native" to JSONObject(window as Map<*, *>), "counters" to JSONObject(counted as Map<*, *>)))
            }
            lastFlush = seconds()
            write()
        }

        private fun write() {
            val lines = synchronized(this) { ArrayList(buffer).also { buffer.clear() } }
            for (data in lines) {
                if (written + data.size > FILE_LIMIT) roll()
                val out = stream ?: runCatching { FileOutputStream(file, true) }.getOrNull()?.also { stream = it } ?: return
                runCatching { out.write(data); written += data.size }.onFailure { return }
            }
            runCatching { stream?.flush() }
        }

        private fun roll() {
            runCatching { stream?.close() }
            stream = null
            part++
            written = 0
            file = File(directory, name(part))
            trim()
        }

        private fun writeMarker() {
            val last = TreeMap<String, Any>(memory())
            last["pid"] = pid
            last["visibleAt"] = seconds()
            runCatching { marker.writeText(JSONObject(last as Map<*, *>).toString()) }
        }

        private fun sync(body: () -> Unit) {
            if (Thread.currentThread() == thread) { body(); return }
            val done = java.util.concurrent.CountDownLatch(1)
            handler.post { try { body() } finally { done.countDown() } }
            done.await(2, java.util.concurrent.TimeUnit.SECONDS)
        }

        fun flushNow() = sync { sampleAndFlush() }

        fun truncate() = sync {
            runCatching { stream?.close() }
            stream = null
            written = 0
            file.delete()
            append(TreeMap(environment()).apply { put("t", "header") })
        }

        fun close() {
            handler.removeCallbacks(tick)
            sync { sampleAndFlush() }
            runCatching { stream?.close() }
            marker.delete()
            thread.quitSafely()
        }
    }
}
