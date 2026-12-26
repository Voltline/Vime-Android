package com.voltline.vime.backup

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import java.io.File

/**
 * Daily snapshots of what the user built up on this phone: learned words,
 * user dictionaries, settings, skins and fonts. They stay in the app's own
 * folder (`files/backups`, kept out of Android's cloud backup), so they cover
 * a mistake, a bad import or a broken upgrade, not an uninstall.
 *
 * A snapshot is a zip of `files/` and `shared_prefs/`, leaving out what the
 * app rebuilds or must not keep: the copied engine assets, Rime's compiled
 * `build` folders, diagnostics, test folders and the clipboard database.
 * Restoring validates and stages the chosen copy, saves the current
 * state separately, then swaps at the next process start before
 * any setting or engine file is open.
 */
object LocalBackups {
    const val KEEP = SnapshotStore.KEEP
    private const val DUE_MS = 20L * 60 * 60 * 1000
    data class Snapshot(val file: File, val time: Long, val size: Long, val beforeRestore: Boolean)

    private fun store(context: Context) =
        SnapshotStore(context.filesDir, File(context.applicationInfo.dataDir, "shared_prefs"))

    fun list(context: Context): List<Snapshot> = with(store(context)) {
        list().map { Snapshot(it, it.lastModified(), it.length(), beforeRestore(it)) }
    }

    /** True also means a recent snapshot already covers this run. */
    @Synchronized
    fun snapshotIfDue(context: Context): Boolean {
        val newest = list(context).firstOrNull { !it.beforeRestore }
        if (newest != null && System.currentTimeMillis() - newest.time in 0 until DUE_MS) return true
        return snapshot(context) != null
    }

    @Synchronized
    fun snapshot(context: Context): File? = store(context).snapshot()

    @Synchronized
    fun prepareRestore(context: Context, snapshot: File) = store(context).prepareRestore(snapshot)

    var restoreFailed = false
        private set

    @Synchronized
    fun applyPendingRestore(context: Context) {
        restoreFailed = try {
            store(context).applyPendingRestore()
            false
        } catch (_: Exception) {
            true
        }
    }
}

/** Takes the daily snapshot while the phone is idle, so nobody is typing. */
class BackupJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Thread {
            val ok = runCatching { LocalBackups.snapshotIfDue(this) }.getOrDefault(false)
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
