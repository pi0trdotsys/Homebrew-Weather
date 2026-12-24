package dev.pi0trdotsys.homebrewweather.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Looks for a new version when nobody opens the app. It is work of its own, not a part of the widgets' refresh, which
 * runs only while a widget is placed. WorkManager keeps it across a reboot and runs it when there is internet.
 */
class UpdateWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        val outcome = try {
            UpdateChecker.checkAndNotify(applicationContext)
        } catch (e: Exception) {
            UpdateWatch.Outcome.FAILED
        }
        // No answer from GitHub: two more tries, then the next period.
        return if (outcome == UpdateWatch.Outcome.FAILED && runAttemptCount < 2) Result.retry() else Result.success()
    }

    companion object {
        private const val WORK_NAME = "app_update_check"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequest.Builder(UpdateWorker::class.java, UpdateChecker.CHECK_EVERY_MS, TimeUnit.MILLISECONDS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                // A little over UpdateChecker.RETRY_AFTER_MS, before which it would not ask again.
                .setBackoffCriteria(BackoffPolicy.LINEAR, 65, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}

/** The app has just been updated: the notification about that version goes, and the check is planned without waiting to be opened. */
class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        UpdateChecker.clearNotification(context)
        UpdateWorker.schedule(context)
    }
}
