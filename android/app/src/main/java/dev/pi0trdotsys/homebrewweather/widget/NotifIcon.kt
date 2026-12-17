package dev.pi0trdotsys.homebrewweather.widget

import dev.pi0trdotsys.homebrewweather.R

/**
 * Which status-bar icon a notification gets: the phenomenon it is about, not the app logo. The channel says most of it
 * (rain, wind, air, UV, severe); the temperature channels split by the alert's number within its place
 * (`scope * 100 + k`): heat ones get the sun, cold and frost ones the snowflake.
 */
object NotifIcon {

    private val HEAT = setOf(2, 17)
    private val COLD = setOf(3, 16, 22)

    /** The drawable for [channelId] and [notificationId]; null keeps the app icon (briefs and previews are about many things). */
    fun forAlert(channelId: String, notificationId: Int): Int? {
        val k = Math.floorMod(notificationId, 100)
        if (k == 23) return R.drawable.ic_stat_sun // the laundry reminder: dry weather, sun
        if (k == 26) return R.drawable.ic_stat_bolt // heavy rain on the radar: a possible storm
        if (k == 24 || k == 25) return R.drawable.ic_stat_haze // morning fog, pollen: haze in the air
        return when (channelId) {
            "rain_alerts" -> R.drawable.ic_stat_rain
            "temp_extreme_alerts" -> when (k) {
                in HEAT -> R.drawable.ic_stat_sun
                in COLD -> R.drawable.ic_stat_snow
                else -> R.drawable.ic_stat_thermo
            }
            "temp_swing_alerts" -> R.drawable.ic_stat_thermo
            "aqi_alerts" -> R.drawable.ic_stat_haze
            "uv_alerts" -> R.drawable.ic_stat_sun
            "gust_alerts" -> R.drawable.ic_stat_wind
            "severe_alerts" -> R.drawable.ic_stat_bolt
            else -> null
        }
    }
}
