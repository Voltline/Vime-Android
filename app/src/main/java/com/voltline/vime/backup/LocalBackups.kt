package com.voltline.vime.backup

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Daily snapshots of what the user built up on this phone: learned words,
 * user dictionaries, settings, skins and fonts. They stay in the app's own
 * folder (`files/backups`, kept out of Android's cloud backup), so they cover
 * a mistake, a bad import or a broken upgrade, not an uninstall.
 *
 * A snapshot is a zip of `files/` and `shared_prefs/`, leaving out what the
 * app rebuilds or must not keep: the copied engine assets, Rime's compiled
 * `build` folders, diagnostics, test folders and the clipboard database.
 * Restoring writes the current state as one more snapshot first, unpacks
 * the chosen one aside, and swaps it in when the process next starts, before
 * any setting or engine file is open.
 */
object LocalBackups {
    const val KEEP = 7
    private const val LIMIT = 64L * 1024 * 1024
    private const val DUE_MS = 20L * 60 * 60 * 1000
    private const val PREFIX = "Vime-"
    private const val SUFFIX = ".zip"
    private const val BEFORE_RESTORE = "-before-restore"
    private val skippedTop = setOf("engine", "backups", "diagnostics", "native-engine-failed")

    data class Snapshot(val file: File, val time: Long, val size: Long, val beforeRestore: Boolean)

    fun folder(context: Context) = File(context.filesDir, "backups")
    private fun prefsFolder(context: Context) = File(context.applicationInfo.dataDir, "shared_prefs")
    private fun staging(context: Context) = File(folder(context), ".restore")
    private fun pending(context: Context) = File(folder(context), ".restore-pending")
    private fun replaced(context: Context) = File(folder(context), ".replaced")

    fun list(context: Context): List<Snapshot> =
        folder(context).listFiles { f -> f.isFile && f.name.startsWith(PREFIX) && f.name.endsWith(SUFFIX) }
            .orEmpty().map { Snapshot(it, it.lastModified(), it.length(), it.name.contains(BEFORE_RESTORE)) }
            .sortedByDescending { it.time }

    /** Takes a snapshot when the newest is about a day old or there is none. */
    @Synchronized
    fun snapshotIfDue(context: Context): Boolean {
        val newest = list(context).firstOrNull { !it.beforeRestore }
        if (newest != null && System.currentTimeMillis() - newest.time < DUE_MS) return false
        return snapshot(context) != null
    }

    /** Writes a snapshot and keeps the newest [KEEP]; null if it failed or grew past the limit. */
    @Synchronized
    fun snapshot(context: Context, beforeRestore: Boolean = false): File? {
        val dir = folder(context).apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val target = File(dir, PREFIX + stamp + (if (beforeRestore) BEFORE_RESTORE else "") + SUFFIX)
        val part = File(dir, target.name + ".part")
        val ok = runCatching {
            var total = 0L
            ZipOutputStream(part.outputStream().buffered()).use { zip ->
                fun add(file: File, name: String) {
                    total += file.length()
                    check(total <= LIMIT) { "Snapshot too large" }
                    zip.putNextEntry(ZipEntry(name).apply { time = file.lastModified() })
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
                context.filesDir.listFiles().orEmpty().filter { it.name !in skippedTop }.forEach { top ->
                    top.walkTopDown().onEnter { !skipped(it) }.filter { it.isFile }.forEach {
                        add(it, "files/" + it.relativeTo(context.filesDir).invariantSeparatorsPath)
                    }
                }
                prefsFolder(context).listFiles { f -> f.isFile && f.name.endsWith(".xml") }.orEmpty()
                    .forEach { add(it, "shared_prefs/" + it.name) }
            }
            check(part.renameTo(target))
        }.isSuccess
        if (!ok) { part.delete(); return null }
        list(context).drop(KEEP).forEach { it.file.delete() }
        return target
    }

    /** Rime rebuilds `build`; test runs keep their own learning under `Testing`. */
    private fun skipped(dir: File) =
        (dir.name == "build" && dir.parentFile?.name?.startsWith("Rime") == true) ||
            (dir.name == "Testing" && dir.parentFile?.name == "Vime")

    /**
     * Saves the current state, unpacks [snapshot] aside and marks it for the
     * next start. The caller then restarts the process.
     */
    @Synchronized
    fun prepareRestore(context: Context, snapshot: File): Boolean = runCatching {
        checkNotNull(snapshot(context, beforeRestore = true)) { "Could not save the current state" }
        val stage = staging(context)
        stage.deleteRecursively()
        stage.mkdirs()
        val root = stage.canonicalPath + File.separator
        var count = 0
        ZipInputStream(snapshot.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                require(entry.name.startsWith("files/") || entry.name.startsWith("shared_prefs/"))
                val out = File(stage, entry.name)
                require(out.canonicalPath.startsWith(root)) { "Entry outside the snapshot" }
                out.parentFile?.mkdirs()
                out.outputStream().use { zip.copyTo(it) }
                count++
            }
        }
        require(count > 0) { "Empty snapshot" }
        pending(context).writeText(snapshot.name)
    }.onFailure { staging(context).deleteRecursively() }.isSuccess

    /**
     * Swaps a prepared snapshot in. Runs first thing in the process, so no
     * preference file or engine store is open yet. Each step moves what is
     * still in place, so an interrupted swap finishes on the next start.
     */
    @Synchronized
    fun applyPendingRestore(context: Context) {
        if (!pending(context).exists()) return
        val stage = staging(context)
        if (!stage.isDirectory) { pending(context).delete(); return }
        val old = replaced(context).apply { mkdirs() }
        swap(File(stage, "files"), context.filesDir, File(old, "files")) { it.name !in skippedTop }
        swap(File(stage, "shared_prefs"), prefsFolder(context), File(old, "shared_prefs")) { it.name.endsWith(".xml") }
        pending(context).delete()
        stage.deleteRecursively()
        old.deleteRecursively()
    }

    private fun swap(from: File, into: File, aside: File, current: (File) -> Boolean) {
        val incoming = from.listFiles().orEmpty()
        if (incoming.isEmpty() && !from.exists()) return
        aside.mkdirs()
        into.mkdirs()
        into.listFiles().orEmpty().filter(current).forEach { it.renameTo(File(aside, it.name)) }
        incoming.forEach { it.renameTo(File(into, it.name)) }
    }
}

/** Takes the daily snapshot while the phone is idle, so nobody is typing. */
class BackupJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Thread {
            val ok = runCatching { LocalBackups.snapshotIfDue(this) }.isSuccess
            jobFinished(params, !ok)
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters) = true

    companion object {
        private const val JOB_ID = 0x56494d42 // "VIMB"

        fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (scheduler.getPendingJob(JOB_ID) != null) return
            scheduler.schedule(JobInfo.Builder(JOB_ID, ComponentName(context, BackupJob::class.java))
                .setRequiresDeviceIdle(true)
                .setRequiresBatteryNotLow(true)
                .setRequiresStorageNotLow(true)
                .setPeriodic(24 * 60 * 60 * 1000L)
                .setPersisted(true)
                .build())
        }
    }
}
