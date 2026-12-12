package com.voltline.vime.update

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.voltline.vime.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Checks GitHub Releases for a newer build, downloads its APK into the
 *  app's cache, verifies it and hands it to the system installer.
 *
 *  Only the app's screens call this. The keyboard never touches the
 *  network: InputParityTest keeps network classes out of ime/ and keyboard/.
 *  Requests carry no identifiers beyond the app version in the User-Agent. */
internal object UpdateManager {
    private const val RELEASES = "https://api.github.com/repos/Voltline/Vime-Android/releases?per_page=10"
    private const val DAY_MS = 24 * 60 * 60 * 1000L

    enum class Problem(val message: String) {
        Network("无法连接 GitHub，请稍后再试"),
        Checksum("安装包校验失败，已删除，请重新下载"),
        Signature("安装包的签名与当前安装的 Vime 不同，无法覆盖安装"),
        Package("下载的文件不是更新版本的 Vime"),
        Storage("无法保存安装包，请检查存储空间"),
    }

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object UpToDate : State
        data class Available(val release: AppRelease) : State
        data class Downloading(val release: AppRelease, val done: Long, val total: Long) : State
        data class Verifying(val release: AppRelease) : State
        data class Ready(val release: AppRelease, val file: File) : State
        data class Failed(val release: AppRelease?, val problem: Problem) : State
    }

    private val mutable = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = mutable
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    /** Set while the user is away granting "install unknown apps". */
    private var installWhenAllowed = false

    private fun store(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences("update", Context.MODE_PRIVATE)

    /** On by default: Android has no store to bring updates. */
    fun autoCheck(context: Context) = store(context).getBoolean("autoCheck", true)
    fun setAutoCheck(context: Context, on: Boolean) {
        store(context).edit().putBoolean("autoCheck", on).apply()
        UpdateJob.schedule(context)
    }

    /** Test builds follow test builds unless the user opts out. */
    fun includesPrereleases(context: Context) = store(context).getBoolean("prereleases", isPrerelease(BuildConfig.VERSION_NAME))
    fun setIncludesPrereleases(context: Context, on: Boolean) {
        store(context).edit().putBoolean("prereleases", on).remove("lastCheck").apply()
    }
    private fun isPrerelease(name: String) = Regex("alpha|beta|rc", RegexOption.IGNORE_CASE).containsMatchIn(name)

    /** The card for this release was closed; it comes back for the next one. */
    fun dismiss(context: Context, release: AppRelease) {
        store(context).edit().putString("dismissed", release.tag).apply()
        if (mutable.value is State.Available) mutable.value = State.Idle
    }
    fun isDismissed(context: Context, release: AppRelease) = store(context).getString("dismissed", null) == release.tag

    /** Opening the app: at most once a day, quietly. */
    fun checkIfDue(context: Context) {
        if (!autoCheck(context) || job?.isActive == true) return
        if (System.currentTimeMillis() - store(context).getLong("lastCheck", 0) < DAY_MS) return
        check(context, manual = false)
    }

    fun check(context: Context, manual: Boolean) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        if (manual) mutable.value = State.Checking
        job = scope.launch {
            val release = try {
                latest(app)
            } catch (e: CancellationException) { throw e } catch (_: Exception) {
                mutable.value = if (manual) State.Failed(null, Problem.Network) else State.Idle
                return@launch
            }
            // Only the app's own check counts: a notification swiped away
            // shouldn't keep the card from showing when Vime next opens.
            store(app).edit().putLong("lastCheck", System.currentTimeMillis()).apply()
            if (release == null) {
                folder(app).deleteRecursively()
                mutable.value = if (manual) State.UpToDate else State.Idle
                return@launch
            }
            if (manual) store(app).edit().remove("dismissed").apply()
            // Seen here, so the background check needn't announce it.
            markNotified(app, release)
            val file = apk(app, release)
            mutable.value = if (file.isFile && release.sha256 != null && digest(file) == release.sha256) State.Ready(release, file)
                else State.Available(release)
        }
    }

    /** Downloads into the cache, resuming a partial file, then checks the
     *  SHA-256, the package name, the version and the signing certificate. */
    fun download(context: Context, release: AppRelease) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        job = scope.launch {
            val target = apk(app, release)
            val part = File(target.path + ".part")
            try {
                val expected = release.sha256 ?: release.sha256Url?.let { url -> get(url, json = false).trim().substringBefore(' ').lowercase() }
                    ?: throw VerifyFailure(Problem.Checksum)
                folder(app).listFiles()?.filter { it.name != part.name && it.name != target.name }?.forEach { it.delete() }
                fetchFile(release, part)
                mutable.value = State.Verifying(release)
                if (digest(part) != expected) { part.delete(); throw VerifyFailure(Problem.Checksum) }
                verifyPackage(app, part)
                if (!part.renameTo(target)) throw VerifyFailure(Problem.Storage)
                mutable.value = State.Ready(release, target)
            } catch (e: CancellationException) {
                mutable.value = State.Available(release)
                throw e
            } catch (e: VerifyFailure) {
                if (e.problem != Problem.Network) part.delete()
                mutable.value = State.Failed(release, e.problem)
            } catch (_: IOException) {
                mutable.value = State.Failed(release, if (app.cacheDir.usableSpace < release.apkSize) Problem.Storage else Problem.Network)
            }
        }
    }

    fun cancel() { job?.cancel() }

    /** The newest release to offer, or null. Blocking; throws when GitHub can't be reached.
     *  The app's check and the background job both come through here. */
    fun latest(context: Context): AppRelease? {
        val list = JSONArray(get(RELEASES, json = true))
        return AppRelease.pick(list, includesPrereleases(context), BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)
    }

    /** One notification per release, and none for one already seen in the app or set aside. */
    fun shouldNotify(context: Context, release: AppRelease) =
        store(context).getString("notified", null) != release.tag && !isDismissed(context, release)
    fun markNotified(context: Context, release: AppRelease) = store(context).edit().putString("notified", release.tag).apply()

    /** Asked once, the first time an update card shows, never at first launch. */
    fun shouldAskForNotifications(context: Context) = !store(context).getBoolean("askedNotifications", false)
    fun markAskedForNotifications(context: Context) = store(context).edit().putBoolean("askedNotifications", true).apply()

    /** Hands the verified APK to the system installer, first sending the user
     *  to allow installs from Vime if they haven't. */
    fun install(context: Context) {
        val ready = mutable.value as? State.Ready ?: return
        if (!context.packageManager.canRequestPackageInstalls()) {
            installWhenAllowed = true
            context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        installWhenAllowed = false
        val uri = FileProvider.getUriForFile(context, context.packageName + ".skins", ready.file)
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Back from the "install unknown apps" screen. */
    fun resume(context: Context) {
        if (installWhenAllowed && context.packageManager.canRequestPackageInstalls()) install(context)
        else installWhenAllowed = false
    }

    /** Mobile data or a hotspot: the APK is large, so the app asks first. */
    fun isMetered(context: Context) = context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered

    private class VerifyFailure(val problem: Problem) : Exception()

    private fun folder(context: Context) = File(context.cacheDir, "updates")
    private fun apk(context: Context, release: AppRelease) =
        File(folder(context).apply { mkdirs() }, release.tag.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".apk")

    private fun open(url: String, json: Boolean, from: Long = 0): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Vime-Android/" + BuildConfig.VERSION_NAME)
            if (json) {
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            }
            if (from > 0) setRequestProperty("Range", "bytes=$from-")
        }

    private fun get(url: String, json: Boolean): String {
        val connection = open(url, json)
        try {
            if (connection.responseCode !in 200..299) throw IOException("HTTP ${connection.responseCode}")
            return connection.inputStream.use { it.readBytes().decodeToString() }
        } finally { connection.disconnect() }
    }

    private suspend fun fetchFile(release: AppRelease, part: File) {
        var from = if (part.isFile) part.length() else 0L
        if (release.apkSize > 0 && from > release.apkSize) { part.delete(); from = 0 }
        val connection = open(release.apkUrl, json = false, from = from)
        try {
            val code = connection.responseCode
            // A server that ignores Range sends the whole file again.
            if (code == 200) from = 0 else if (code != 206) throw IOException("HTTP $code")
            val total = if (release.apkSize > 0) release.apkSize else from + connection.contentLengthLong
            RandomAccessFile(part, "rw").use { out ->
                out.setLength(from)
                out.seek(from)
                connection.inputStream.use { input ->
                    val buffer = ByteArray(64 * 1024)
                    var done = from
                    var shown = 0L
                    mutable.value = State.Downloading(release, done, total)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        done += n
                        if (done - shown >= 512 * 1024 || done == total) {
                            shown = done
                            mutable.value = State.Downloading(release, done, total)
                        }
                    }
                }
            }
        } finally { connection.disconnect() }
    }

    private fun digest(file: File): String {
        val sha = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) { val n = input.read(buffer); if (n < 0) break; sha.update(buffer, 0, n) }
        }
        return sha.digest().joinToString("") { "%02x".format(it) }
    }

    /** The same package, a newer version, and a certificate the installed app has. */
    @Suppress("DEPRECATION")
    private fun verifyPackage(context: Context, file: File) {
        val pm = context.packageManager
        val archive = pm.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNING_CERTIFICATES)
            ?: throw VerifyFailure(Problem.Package)
        if (archive.packageName != context.packageName || archive.longVersionCode <= BuildConfig.VERSION_CODE)
            throw VerifyFailure(Problem.Package)
        // Before Android 13 an archive may come back without its signing info.
        val signers = certificates(archive).ifEmpty { certificates(pm.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNATURES)) }
        val installed = certificates(pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES))
        if (signers.isEmpty() || signers.intersect(installed).isEmpty()) throw VerifyFailure(Problem.Signature)
    }

    @Suppress("DEPRECATION")
    private fun certificates(info: PackageInfo?): Set<String> {
        val signing = info?.signingInfo
        val list = when {
            signing == null -> info?.signatures
            signing.hasMultipleSigners() -> signing.apkContentsSigners
            else -> signing.signingCertificateHistory
        }
        return list.orEmpty().map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }
}
