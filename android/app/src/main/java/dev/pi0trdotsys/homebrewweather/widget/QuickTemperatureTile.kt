package dev.pi0trdotsys.homebrewweather.widget

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.pi0trdotsys.homebrewweather.R

/** What the quick-settings tile says, from the newest cached forecast (the same pick as the outdoor-temperature export). */
object QuickTile {
    data class Face(val label: String, val subtitle: String?)

    fun face(row: OutdoorTemperatureExport.Row?): Face {
        if (row == null) return Face("––°", null)
        val sub = if (row.maxC != null && row.minC != null) "▲${Math.round(row.maxC)}° ▼${Math.round(row.minC)}°" else null
        return Face("${Math.round(row.tempC)}°", sub)
    }
}

/**
 * A quick-settings tile with the temperature on it: pull down the shade and it is there, tap to open the app. It reads the
 * widgets' own cache and never touches the network.
 */
class QuickTemperatureTile : TileService() {

    override fun onStartListening() = refresh()

    override fun onClick() {
        val open = packageManager.getLaunchIntentForPackage(packageName)?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) } ?: return
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(open)
        }
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val now = System.currentTimeMillis()
        val candidates = WeatherWidgetProvider.allWidgetIds(this).toList().mapNotNull { id ->
            val place = WidgetPrefs.getCity(this, id) ?: return@mapNotNull null
            val weather = WidgetPrefs.getCachedWeather(this, id, place) ?: return@mapNotNull null
            OutdoorTemperatureExport.Candidate(weather, WidgetPrefs.getCachedWeatherUpdatedAt(this, id, place))
        }
        val face = QuickTile.face(OutdoorTemperatureExport.pick(candidates, now))
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_rain)
        tile.label = face.label
        if (Build.VERSION.SDK_INT >= 29) tile.subtitle = face.subtitle
        tile.state = if (face.subtitle == null) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        tile.updateTile()
    }
}
