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
 *   adb shell am broadcast -n <debug package>/.widget.DebugLiveReceiver --es mode storm   (a storm in ~2 h)
 *
 * With a mode it uses a made-up forecast for Wrocław; without one, whatever the widgets have cached. "--ei in 40" moves
 * the rain or the storm to 40 minutes from now. "--ei widget 1" sends the alerts too, the way a refresh of that widget
 * would; another number is another widget with the same city.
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
                val source = mode?.let { fake(it, intent.getIntExtra("in", -1)) }
                LiveNotifications.debugSources = source?.let { listOf(it) }
                val widget = intent.getIntExtra("widget", 0)
                if (source != null && widget != 0) WeatherNotifier.evaluate(app, widget, source.city, source.weather)
                LiveNotifications.refresh(app)
            } finally {
                LiveNotifications.debugSources = null
                pending.finish()
            }
        }.start()
    }

    private fun fake(mode: String, inMinutes: Int): LiveNotifications.Source {
        val now = System.currentTimeMillis()
        val quarter = now - now % QUARTER_MS
        // Fifteen-minute steps from the real clock, at UTC+0.
        val wetFrom = when {
            mode == "falling" -> -1
            mode == "dry" -> 99
            inMinutes >= 0 -> ((now + inMinutes * 60_000L - quarter) / QUARTER_MS).toInt()
            mode == "storm" -> 8
            else -> 1 // "rain": dry now, wet from the next quarter hour
        }
        fun wet(i: Int) = i >= wetFrom && (mode != "falling" || i < 5)
        val steps = (0 until 12).map { i -> RainNowcast.Step(WeatherApi.localMinuteIso(quarter + i * QUARTER_MS, 0), if (wet(i)) 0.2 else 0.0) }
        val hour = now - now % (4 * QUARTER_MS)
        val hourly = (0 until 24).map { h ->
            // the quarters of this hour, counted like the steps; it all ends with the last of those
            val first = ((hour - quarter) / QUARTER_MS).toInt() + h * 4
            val rains = (first until first + 4).any { it in 0 until 12 && wet(it) }
            val code = if (!rains) 3 else if (mode == "storm") 95 else 61
            WeatherApi.HourlyEntry(WeatherApi.localMinuteIso(hour + h * 4 * QUARTER_MS, 0), if (rains) 90 else 5, code)
        }
        val weather = WeatherApi.WeatherData(
            isDay = true, currentWeatherCode = if (wet(0)) hourly[0].weatherCode else 3, currentTemperature = 14.0,
            daily = emptyList(), utcOffsetSeconds = 0, nowcast = steps, hourly = hourly,
        )
        return LiveNotifications.Source(WidgetCity(51.1079, 17.0385, "Wrocław", false), weather, now)
    }

    private companion object {
        const val QUARTER_MS = 15 * 60_000L
    }
}
