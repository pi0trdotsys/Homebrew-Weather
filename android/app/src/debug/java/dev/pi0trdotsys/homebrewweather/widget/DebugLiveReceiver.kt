package dev.pi0trdotsys.homebrewweather.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * DEV-ONLY: runs [LiveNotifications.refresh] on demand, so the status bar temperature and the rain
 * countdown can be checked on an emulator without waiting for the periodic worker or a network:
 *
 *   adb shell am broadcast -n <debug package>/.widget.DebugLiveReceiver --es mode rain    (rain in ~15 min)
 *   adb shell am broadcast -n <debug package>/.widget.DebugLiveReceiver --es mode falling (raining now)
 *   adb shell am broadcast -n <debug package>/.widget.DebugLiveReceiver --es mode dry     (nothing coming)
 *
 * With a mode it uses a made-up forecast for Wrocław; without one, whatever the widgets have cached.
 * Debug builds only (see src/debug/AndroidManifest.xml); absent from release.
 */
class DebugLiveReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val mode = intent.getStringExtra("mode")
        val pending = goAsync()
        Thread {
            try {
                val app = context.applicationContext
                if (mode == "update") {
                    // The "new version" notification: pretend an older version is installed first (see
                    // UpdateChecker.installedVersion) and clear what it remembers of earlier checks.
                    app.getSharedPreferences("update_prefs", Context.MODE_PRIVATE).edit()
                        .putString("debug_installed_version", "0.6.0-beta.1").remove("notified_tag").remove("last_success").remove("last_attempt").apply()
                    dev.pi0trdotsys.homebrewweather.update.UpdateChecker.checkAndNotify(app)
                    return@Thread
                }
                LiveNotifications.debugSources = mode?.let { listOf(fake(it)) }
                LiveNotifications.refresh(app)
            } finally {
                LiveNotifications.debugSources = null
                pending.finish()
            }
        }.start()
    }

    private fun fake(mode: String): LiveNotifications.Source {
        val now = System.currentTimeMillis()
        val quarter = now - now % (15 * 60_000L)
        // Fifteen-minute steps from the real clock, at UTC+0.
        val wetFrom = when (mode) {
            "falling" -> -1
            "dry" -> 99
            else -> 1 // "rain": dry now, wet from the next quarter hour
        }
        val steps = (0 until 12).map { i ->
            val wet = i >= wetFrom && (mode != "falling" || i < 5)
            RainNowcast.Step(WeatherApi.localMinuteIso(quarter + i * 15 * 60_000L, 0), if (wet) 0.2 else 0.0)
        }
        val weather = WeatherApi.WeatherData(
            isDay = true, currentWeatherCode = 3, currentTemperature = 14.0,
            daily = emptyList(), utcOffsetSeconds = 0, nowcast = steps,
            hourly = listOf(WeatherApi.HourlyEntry("2026-11-28T12:00", 0, 3)),
        )
        return LiveNotifications.Source(WidgetCity(51.1079, 17.0385, "Wrocław", false), weather, now)
    }
}
