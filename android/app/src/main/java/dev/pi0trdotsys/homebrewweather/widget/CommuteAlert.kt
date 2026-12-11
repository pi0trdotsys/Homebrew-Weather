package dev.pi0trdotsys.homebrewweather.widget

/** The trip the user wants a warning for: when it starts, how long it takes, and on which days. */
data class CommuteWindow(val fromHour: Int, val hours: Int, val weekdaysOnly: Boolean)

/**
 * "Rain on your way, 7-8" — a warning timed to when someone actually leaves, not to when the weather turns.
 *
 * It fires once per day and window, in the [LEAD_MINUTES] before the trip starts, if any hour of the trip is wet (rain,
 * snow or a storm: a chance of at least [WET_POP], or measurable rain, or the weather code says so). Pure: given the
 * forecast hours, the local clock and the window, it answers with what to say or null.
 */
object CommuteAlert {

    const val LEAD_MINUTES = 90
    const val WET_POP = 50

    enum class Kind { RAIN, SNOW, STORM }

    data class Alert(val kind: Kind, val from: Int, val to: Int)

    /**
     * [localMinutes] is minutes since local midnight; [dayOfWeek] 0 Sunday .. 6 Saturday (null: unknown, never skipped).
     */
    fun evaluate(window: CommuteWindow, hours: List<WeatherApi.HourlyEntry>, localMinutes: Int, dayOfWeek: Int?): Alert? {
        if (window.weekdaysOnly && dayOfWeek != null && (dayOfWeek == 0 || dayOfWeek == 6)) return null
        val start = window.fromHour * 60
        if (localMinutes < start - LEAD_MINUTES || localMinutes >= start) return null
        val to = (window.fromHour + window.hours).coerceAtMost(24)
        var worst: Kind? = null
        for (h in hours) {
            val hr = h.time.substringAfter('T', "").take(2).toIntOrNull() ?: continue
            if (hr < window.fromHour || hr >= to) continue
            val kind = Wmo.wmoToKind(h.weatherCode)
            val wet = h.precipitationProbability >= WET_POP || (!h.precipitationMm.isNaN() && h.precipitationMm >= 0.3) ||
                kind == "rain" || kind == "snow" || kind == "thunder"
            if (!wet) continue
            val k = when (kind) { "thunder" -> Kind.STORM; "snow" -> Kind.SNOW; else -> Kind.RAIN }
            worst = if (worst == null || k.ordinal > worst.ordinal) k else worst
        }
        return worst?.let { Alert(it, window.fromHour, to) }
    }
}
