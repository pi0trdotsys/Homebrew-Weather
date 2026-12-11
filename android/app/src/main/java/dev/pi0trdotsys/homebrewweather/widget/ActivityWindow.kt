package dev.pi0trdotsys.homebrewweather.widget

import kotlin.math.abs

/** What the user wants a good hour of weather for. Off by default; chosen in ./settings (`settings:activity`). */
enum class Activity(val storage: String) {
    OFF("off"), RUN("run"), BIKE("bike"), LAUNDRY("laundry");

    companion object {
        fun fromStorage(raw: String?): Activity = entries.firstOrNull { it.storage == raw } ?: OFF
    }
}

/**
 * "A good time to run today: 18-19" — the stretch of today's remaining daylight hours whose weather suits the activity.
 *
 * An hour suits it when it is dry (low chance and no measurable rain), not too windy, in a comfortable temperature range, and
 * daylight (laundry: and mid-day). Unknown readings never rule an hour out and never make it good: an hour needs a known
 * temperature. A window is at least [minHours] long (laundry needs longer, to dry); the best is the longest, then the one
 * nearest the activity's ideal temperature, then the earliest. A window that is already over is not offered.
 *
 * Pure: hours come in as the forecast's own, with "local" clock strings. Mirrored nowhere: this is a widget-and-notification feature.
 */
object ActivityWindow {

    data class Window(val from: Int, val to: Int) {
        override fun toString() = "$from-$to"
    }

    private data class Profile(
        val tempFrom: Double, val tempTo: Double, val ideal: Double,
        val maxPop: Int, val maxGust: Double, val minHours: Int,
        val dayFrom: Int, val dayTo: Int,
    )

    private val PROFILES = mapOf(
        Activity.RUN to Profile(3.0, 22.0, 12.0, 30, 40.0, 1, 6, 21),
        Activity.BIKE to Profile(8.0, 29.0, 18.0, 20, 30.0, 2, 6, 21),
        Activity.LAUNDRY to Profile(10.0, 40.0, 22.0, 20, 45.0, 4, 9, 17),
    )

    /** The hour of the day (0-23) in a forecast time string like "2026-12-11T14:00". */
    private fun hourOf(time: String): Int? = time.substringAfter('T', "").take(2).toIntOrNull()

    /**
     * The best window for [activity] among [hours], or null. [nowHour] is the local hour now: earlier hours are past, and the
     * current one counts only from its start.
     */
    fun best(hours: List<WeatherApi.HourlyEntry>, activity: Activity, nowHour: Int): Window? {
        val p = PROFILES[activity] ?: return null
        val good = hours.mapNotNull { h ->
            val hr = hourOf(h.time) ?: return@mapNotNull null
            if (hr < nowHour || hr < p.dayFrom || hr >= p.dayTo) return@mapNotNull null
            if (h.temperature.isNaN() || h.temperature < p.tempFrom || h.temperature > p.tempTo) return@mapNotNull null
            if (h.isDay == false) return@mapNotNull null
            if (h.precipitationProbability > p.maxPop) return@mapNotNull null
            if (!h.precipitationMm.isNaN() && h.precipitationMm >= 0.1) return@mapNotNull null
            if (!h.windGustKmh.isNaN() && h.windGustKmh > p.maxGust) return@mapNotNull null
            val kind = Wmo.wmoToKind(h.weatherCode)
            if (kind == "rain" || kind == "snow" || kind == "thunder" || kind == "fog") return@mapNotNull null
            hr to h.temperature
        }.distinctBy { it.first }.sortedBy { it.first }
        val runs = mutableListOf<List<Pair<Int, Double>>>()
        var cur = mutableListOf<Pair<Int, Double>>()
        for (g in good) {
            if (cur.isNotEmpty() && g.first != cur.last().first + 1) { runs += cur; cur = mutableListOf() }
            cur += g
        }
        if (cur.isNotEmpty()) runs += cur
        return runs.filter { it.size >= p.minHours }
            .minWithOrNull(
                compareBy<List<Pair<Int, Double>>> { -it.size }
                    .thenBy { run -> run.map { abs(it.second - p.ideal) }.average() }
                    .thenBy { it.first().first },
            )?.let { Window(it.first().first, it.last().first + 1) }
    }
}
