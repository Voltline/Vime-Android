package com.voltline.vime.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.text.format.Formatter
import com.voltline.vime.MainActivity
import com.voltline.vime.R
import com.voltline.vime.app.AppLocale
import com.voltline.vime.app.resolveAppLocale
import com.voltline.vime.app.translate
import com.voltline.vime.app.translateFmt
import com.voltline.vime.ime.KeyboardPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Checks for an update once a day while Vime isn't open, and posts a
 *  notification for a release the user hasn't seen. Runs in the app's
 *  process through JobScheduler; the keyboard isn't involved. */
class UpdateJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        if (!UpdateManager.autoCheck(this)) return false
        running = scope.launch {
            val failed = try {
                UpdateManager.latest(this@UpdateJob)?.let { release ->
                    // Without permission nothing is shown, so it stays unannounced for later.
                    if (UpdateManager.shouldNotify(this@UpdateJob, release) && notify(this@UpdateJob, release))
                        UpdateManager.markNotified(this@UpdateJob, release)
                }
                false
            } catch (_: Exception) { true }
            jobFinished(params, failed)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        return true
    }

    companion object {
        private const val JOB_ID = 0x56494d45 // "VIME"
        private const val CHANNEL = "updates"
        private const val NOTIFICATION_ID = 1
        const val EXTRA = "update_notification"

        /** Daily while automatic checks are on; kept across reboots. */
        fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (!UpdateManager.autoCheck(context)) {
                scheduler.cancel(JOB_ID)
                return
            }
            if (scheduler.getPendingJob(JOB_ID) != null) return
            scheduler.schedule(JobInfo.Builder(JOB_ID, ComponentName(context, UpdateJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setRequiresBatteryNotLow(true)
                .setPeriodic(24 * 60 * 60 * 1000L)
                .setPersisted(true)
                .build())
        }

        fun canNotify(context: Context) = android.os.Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        private fun notify(context: Context, release: AppRelease): Boolean {
            if (!canNotify(context)) return false
            val locale = resolveAppLocale(AppLocale.fromCode(KeyboardPrefs(context).appLanguage))
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, translate("更新", locale), NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(context, 0,
                Intent(context, MainActivity::class.java).putExtra("open_page", "About").putExtra(EXTRA, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            manager.notify(NOTIFICATION_ID, android.app.Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_vime)
                .setColor(0xFF1C64E8.toInt())
                .setContentTitle(translate("Vime 有新版本", locale))
                .setContentText(translateFmt("版本 %s · 安装包 %s", locale, release.versionName,
                    Formatter.formatShortFileSize(context, release.apkSize)))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build())
            return true
        }
    }
}
