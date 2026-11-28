package dev.pi0trdotsys.homebrewweather.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** What the installer is doing, for the update screen: see [UpdateInstaller.listener]. */
object UpdateEvents {
    /** (status, detail): `downloading`/`verifying`/`installing`/`needs-confirmation`/`done`/`failed`. */
    @Volatile
    var listener: ((String, String?) -> Unit)? = null

    @Volatile
    var progressListener: ((Long, Long) -> Unit)? = null

    fun status(status: String, detail: String? = null) {
        listener?.invoke(status, detail)
    }
}

/**
 * Downloads a release's APK, checks it, and hands it to Android's installer.
 *
 * Nothing is installed behind the user's back: Android asks for a confirmation (and, once, for permission
 * to install apps from this one). What this adds is that the APK is only handed over after it has passed
 * the checks the system would not make for us:
 *
 * - it came from this project's release downloads ([ReleaseFeed.trusted]);
 * - its SHA-256 matches the one GitHub published for the file, when there is one;
 * - it is this app, at the version the release says, newer than the installed one;
 * - it is signed with the same key as the installed app. (Android refuses an update signed with another
 *   key anyway; this says so before any prompt rather than after.)
 *
 * A debug build skips the last two: it is a different package signed with a different key, and updating it
 * from a release APK is only ever a way to exercise the rest of the flow.
 */
object UpdateInstaller {

    private const val MAX_APK_BYTES = 120L * 1024 * 1024
    const val ACTION_STATUS = "dev.pi0trdotsys.homebrewweather.UPDATE_STATUS"

    private fun debuggable(context: Context) = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    /** Whether Android lets this app start an install (the "install unknown apps" switch, API 26+). */
    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    /** The system screen where that switch for this app lives. */
    fun permissionIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun updatesDir(context: Context) = File(context.cacheDir, "updates").apply { mkdirs() }

    /** Downloads [release]'s APK and installs it (the system asks the user to confirm). Blocking: not for the main thread. */
    fun update(context: Context, release: Release) {
        try {
            UpdateEvents.status("downloading")
            val file = download(context, release) { done, total -> UpdateEvents.progressListener?.invoke(done, total) }
            UpdateEvents.status("verifying")
            verify(context, file, release)?.let {
                file.delete()
                UpdateEvents.status("failed", it)
                return
            }
            UpdateEvents.status("installing")
            install(context, file)
        } catch (e: Exception) {
            UpdateEvents.status("failed", e.message ?: "update failed")
        }
    }

    /** Streams the APK into the cache, checking its size and, if known, its SHA-256 as it goes. */
    fun download(context: Context, release: Release, progress: (Long, Long) -> Unit): File {
        require(ReleaseFeed.trusted(release.apkUrl)) { "not a download link of this project" }
        val dir = updatesDir(context)
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "update.apk")
        val conn = URL(release.apkUrl).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.setRequestProperty("User-Agent", "Homebrew-Weather-update-check")
            if (conn.responseCode !in 200..299) throw RuntimeException("download answered ${conn.responseCode}")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.apkSize
            if (total > MAX_APK_BYTES) throw RuntimeException("the file is unexpectedly large")
            val digest = MessageDigest.getInstance("SHA-256")
            var done = 0L
            conn.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        done += n
                        if (done > MAX_APK_BYTES) throw RuntimeException("the file is unexpectedly large")
                        progress(done, total)
                    }
                }
            }
            if (release.apkSize > 0 && done != release.apkSize) throw RuntimeException("the download is incomplete")
            val hex = digest.digest().joinToString("") { "%02x".format(it) }
            if (release.sha256 != null && hex != release.sha256) throw RuntimeException("the download does not match its checksum")
        } catch (e: Exception) {
            file.delete()
            throw e
        } finally {
            conn.disconnect()
        }
        return file
    }

    /** Null if [file] is acceptable, else why not (see the class doc for the checks). */
    fun verify(context: Context, file: File, release: Release): String? {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        val archive = pm.getPackageArchiveInfo(file.path, flags) ?: return "the file is not a valid APK"
        if (debuggable(context)) return null
        if (archive.packageName != context.packageName) return "the file belongs to another app"
        val archiveVersion = AppVersion.parse(archive.versionName)
        if (archiveVersion != release.version) return "the file's version is not the release's"
        val installed = pm.getPackageInfo(context.packageName, 0)
        if (versionCode(archive) <= versionCode(installed)) return "the file is not newer than the installed app"
        val own = signers(pm.getPackageInfo(context.packageName, flags))
        val theirs = signers(archive)
        if (own.isEmpty() || theirs.isEmpty() || own.intersect(theirs).isEmpty()) return "the file is signed with a different key"
        return null
    }

    private fun versionCode(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()

    /** SHA-256 fingerprints of the certificates the package is signed with. */
    private fun signers(info: PackageInfo): Set<String> {
        val raw = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else @Suppress("DEPRECATION") info.signatures
        return raw.orEmpty().map { sig -> MessageDigest.getInstance("SHA-256").digest(sig.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
    }

    /** Hands [file] to the package installer; the result comes back to [UpdateStatusReceiver]. */
    fun install(context: Context, file: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        if (!debuggable(context)) params.setAppPackageName(context.packageName)
        params.setSize(file.length())
        // From Android 12, an app that installed itself before may update without a prompt; otherwise the system asks.
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            file.inputStream().use { input ->
                session.openWrite("update.apk", 0, file.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            val callback = PendingIntent.getBroadcast(
                context, sessionId,
                Intent(context, UpdateStatusReceiver::class.java).setAction(ACTION_STATUS),
                PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0,
            )
            session.commit(callback.intentSender)
        }
    }
}

/** The installer's answers: asks for the user's confirmation when it wants it, and reports how it ended. */
class UpdateStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (confirm != null) {
                    UpdateEvents.status("needs-confirmation")
                    try {
                        context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (e: Exception) {
                        UpdateEvents.status("failed", "could not open the installer")
                    }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> UpdateEvents.status("done")
            PackageInstaller.STATUS_FAILURE_ABORTED -> UpdateEvents.status("failed", "cancelled")
            else -> UpdateEvents.status("failed", message ?: "the installer refused the update")
        }
    }
}
