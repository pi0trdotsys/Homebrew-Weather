package dev.pi0trdotsys.homebrewweather.widget

/**
 * Black ice: water on the road that is about to freeze. Looks at the next [LOOKAHEAD_HOURS] hours of the forecast for
 * either freezing rain / drizzle outright, or a wet hour (rain, drizzle, measurable precipitation) followed within
 * [FREEZE_WITHIN_HOURS] hours by an hour at or below freezing. Snow is not it: a dry snow cover is another danger.
 *
 * Pure: hours come in as the forecast's own, "local" clock strings; the first hour of the list is taken as now.
 */
object BlackIce {

    const val LOOKAHEAD_HOURS = 12
    const val FREEZE_WITHIN_HOURS = 6
    const val FREEZE_C = 0.0

    private val FREEZING_RAIN_CODES = setOf(56, 57, 66, 67)

    /** The local hour (0-23) the ice becomes likely, or null when there is no risk in the window. */
    fun risk(hours: List<WeatherApi.HourlyEntry>): Int? {
        val window = hours.take(LOOKAHEAD_HOURS)
        fun hourOf(h: WeatherApi.HourlyEntry) = h.time.substringAfter('T', "").take(2).toIntOrNull()
        fun wet(h: WeatherApi.HourlyEntry): Boolean {
            if (!h.precipitationMm.isNaN() && h.precipitationMm >= 0.1) return Wmo.wmoToKind(h.weatherCode) != "snow"
            return h.weatherCode in 51..55 || h.weatherCode in 61..65 || h.weatherCode in 80..82
        }
        for ((i, h) in window.withIndex()) {
            if (h.weatherCode in FREEZING_RAIN_CODES) return hourOf(h)
            if (!wet(h)) continue
            for (j in i..minOf(i + FREEZE_WITHIN_HOURS, window.lastIndex)) {
                val t = window[j].temperature
                if (!t.isNaN() && t <= FREEZE_C) return hourOf(window[j])
            }
        }
        return null
    }
}

/** A morning "good washing weather" reminder: today's best laundry window, offered from [FROM_HOUR] to [TO_HOUR]. */
object LaundryToday {
    const val FROM_HOUR = 6
    const val TO_HOUR = 11

    fun window(hours: List<WeatherApi.HourlyEntry>, nowHour: Int): ActivityWindow.Window? =
        if (nowHour !in FROM_HOUR..TO_HOUR) null else ActivityWindow.best(hours, Activity.LAUNDRY, nowHour)
}
