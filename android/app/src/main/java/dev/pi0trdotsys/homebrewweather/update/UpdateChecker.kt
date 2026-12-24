package dev.pi0trdotsys.homebrewweather.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.util.Log
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.pi0trdotsys.homebrewweather.R
import dev.pi0trdotsys.homebrewweather.widget.CapacitorStorage
import dev.pi0trdotsys.homebrewweather.widget.WeatherNotifier
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar

/**
 * Knows whether a newer version of the app has been published, and tells the user once.
 *
 * ## What it does on the network
 *
 * One GET of GitHub's public "list releases" for this project, no account, no token, and a User-Agent
 * that names only this feature: nothing about the person or the phone is sent. It runs at most once
 * every [CHECK_EVERY_MS] (and, after a failure, not before [RETRY_AFTER_MS]), from [UpdateWorker]
 * in the background and from the app being opened, and can be switched off in
 * ./settings (`settings:update-check-enabled`). A button there checks on demand either way.
 *
 * ## Which versions count
 *
 * See [ReleaseFeed.newer]: betas are offered only to someone already on a beta.
 */
object UpdateChecker {

    private const val TAG = "UpdateChecker"
    private const val PREFS = "update_prefs"
    private const val CHANNEL = "app_updates"

    /** Not a bound the notifier's own ids reach: those stay below 500 million. */
    const val NOTIFICATION_ID = 900_000_003

    /** Android cuts a notification's text at 1024 characters. */
    private const val MAX_TEXT = 1_000

    const val CHECK_EVERY_MS = 12L * 60 * 60 * 1000
    const val RETRY_AFTER_MS = 60L * 60 * 1000

    sealed class Result {
        /** The setting is off and nobody asked. */
        data object Disabled : Result()
        data class Current(val installed: AppVersion) : Result()
        data class Available(val release: Release, val installed: AppVersion) : Result()
        data class Failed(val message: String) : Result()
    }

    /**
     * Whether a check is due: never done, [CHECK_EVERY_MS] since the last success and [RETRY_AFTER_MS]
     * since the last attempt, or the clock has gone backwards. Pure.
     */
    fun due(nowMs: Long, lastSuccessMs: Long, lastAttemptMs: Long): Boolean {
        if (lastSuccessMs <= 0L) return nowMs - lastAttemptMs >= RETRY_AFTER_MS || lastAttemptMs <= 0L
        if (nowMs < lastSuccessMs || nowMs < lastAttemptMs) return true
        return nowMs - lastSuccessMs >= CHECK_EVERY_MS && nowMs - lastAttemptMs >= RETRY_AFTER_MS
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun debuggable(context: Context) = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    /** The installed version. A debug build can pretend to be older (`debug_installed_version` in update_prefs) to try an update. */
    fun installedVersion(context: Context): AppVersion? {
        if (debuggable(context)) AppVersion.parse(prefs(context).getString("debug_installed_version", null))?.let { return it }
        val name = try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        } catch (e: Exception) {
            null
        }
        return AppVersion.parse(name?.removeSuffix("-debug"))
    }

    /** The release found by the last check, if it is still newer than what is installed. */
    fun cachedAvailable(context: Context): Release? {
        val installed = installedVersion(context) ?: return null
        val release = ReleaseStore.fromJson(prefs(context).getString("latest", null)) ?: return null
        return release.takeIf { it.version > installed }
    }

    /** The notes of every version between the installed one and the one offered, newest first. */
    fun cachedChanges(context: Context): List<VersionNotes> {
        val installed = installedVersion(context) ?: return emptyList()
        return NotesStore.fromJson(prefs(context).getString("changes", null)).filter { it.version > installed }
    }

    fun lastCheckedAt(context: Context): Long = prefs(context).getLong("last_success", 0L)

    /**
     * Looks for a newer version. With [force] it always asks GitHub (the button); without it, only when
     * the setting is on and a check is [due], and otherwise answers from the last one. Not for the main thread.
     */
    fun check(context: Context, force: Boolean): Result {
        val installed = installedVersion(context) ?: return Result.Failed("unknown installed version")
        val enabled = CapacitorStorage.updateCheckEnabled(context)
        if (!force && !enabled) return Result.Disabled
        val p = prefs(context)
        val now = System.currentTimeMillis()
        if (!force && !due(now, p.getLong("last_success", 0L), p.getLong("last_attempt", 0L))) {
            return cachedAvailable(context)?.let { Result.Available(it, installed) } ?: Result.Current(installed)
        }
        p.edit().putLong("last_attempt", now).apply()
        return try {
            val releases = ReleaseFeed.parse(fetchFeed())
            val since = ReleaseFeed.since(releases, installed)
            val newer = since.firstOrNull()
            p.edit()
                .putLong("last_success", now)
                .putString("latest", newer?.let { ReleaseStore.toJson(it) })
                .putString("changes", NotesStore.toJson(since.map { VersionNotes(it.version, it.notes) }))
                .apply()
            newer?.let { Result.Available(it, installed) } ?: Result.Current(installed)
        } catch (e: Exception) {
            Log.w(TAG, "update check failed", e)
            Result.Failed(e.message ?: "network error")
        }
    }

    private fun fetchFeed(): String {
        val conn = URL("https://api.github.com/repos/${ReleaseFeed.REPO}/releases?per_page=30").openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            conn.setRequestProperty("User-Agent", "Homebrew-Weather-update-check")
            if (conn.responseCode !in 200..299) throw RuntimeException("GitHub answered ${conn.responseCode}")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            if (body.length > 4_000_000) throw RuntimeException("unexpectedly large answer")
            return body
        } finally {
            conn.disconnect()
        }
    }

    /** From [UpdateWorker]: checks if a check is due and tells the user about a new version, once (see [UpdateWatch]). */
    fun checkAndNotify(context: Context): UpdateWatch.Outcome = UpdateWatch.run(object : UpdateWatch.Phone {
        override fun check() = check(context, force = false)
        override val inUse get() = UpdateRequest.appOnScreen
        override val allowed get() = notificationsAllowed(context)
        override var said: String?
            get() = prefs(context).getString("notified_tag", null)
            set(tag) = prefs(context).edit().putString("notified_tag", tag).apply()

        override fun say(release: Release) = notify(context, release)
        override fun clear() = clearNotification(context)
    })

    /** Android's permission, its switch for the whole app and the one for this channel. */
    fun notificationsAllowed(context: Context): Boolean {
        val manager = NotificationManagerCompat.from(context)
        return WeatherNotifier.hasPermission(context) && manager.areNotificationsEnabled() &&
            manager.getNotificationChannelCompat(CHANNEL)?.importance != NotificationManagerCompat.IMPORTANCE_NONE
    }

    /** The user has met the new version in the app, so a notification about it would only repeat it. */
    fun markKnown(context: Context) {
        val release = cachedAvailable(context) ?: return
        prefs(context).edit().putString("notified_tag", release.tag).apply()
        clearNotification(context)
    }

    /** Shows what changed since the installed version and an "Update" button. False when Android did not take it. */
    private fun notify(context: Context, release: Release): Boolean {
        val texts = CapacitorStorage.lang(context).texts
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(texts.channelUpdates.first)
                .setDescription(texts.channelUpdates.second)
                .setShowBadge(false)
                .build(),
        )
        val changes = cachedChanges(context).flatMap { ReleaseFeed.changeLines(it.body) }.distinct()
        val text = if (changes.isEmpty()) texts.updateAvailableText else UpdateWatch.summary(changes, MAX_TEXT, texts::updateMoreChanges)
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_update)
            .setContentTitle(texts.updateAvailableTitle(release.version.toString()))
            .setContentText(text.replace('\n', ' '))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open(context, install = false))
            .addAction(0, texts.updateAction, open(context, install = true))
            .setAutoCancel(true)
            .setSilent(UpdateWatch.quietHour(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)))
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        return try {
            manager.notify(NOTIFICATION_ID, builder.build())
            true
        } catch (e: SecurityException) {
            false // permission revoked between the check and the call
        }
    }

    /** One request code per target: extras alone do not tell two pending intents apart. */
    private fun open(context: Context, install: Boolean): PendingIntent = PendingIntent.getActivity(
        context, if (install) 7_301 else 7_300,
        Intent(context, UpdateOpenActivity::class.java)
            .putExtra(UpdateOpenActivity.EXTRA_INSTALL, install)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Removes the "new version" notification (the user is on the update screen, or has updated). */
    fun clearNotification(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        } catch (e: Exception) {
            // nothing to cancel
        }
    }
}
