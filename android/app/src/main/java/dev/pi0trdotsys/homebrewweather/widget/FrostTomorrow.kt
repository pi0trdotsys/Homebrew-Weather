package dev.pi0trdotsys.homebrewweather.widget

import kotlin.math.roundToInt

/**
 * "Tomorrow morning: frost": a warning the evening before a night that goes below zero, while there is still time to bring in
 * the plants, cover the windscreen or plug in the car. It is its own heads-up, separate from the evening preview, and goes out
 * at the same evening hour.
 */
object FrostTomorrow {

    /** Tomorrow's low must be below this to count as a frost. */
    const val BELOW_C = 0.0

    /** Tomorrow's forecast low, rounded, when it is a frost; null otherwise (and when there is no tomorrow). */
    fun lowIfFrost(weather: WeatherApi.WeatherData): Int? {
        val today = weather.hourly.firstOrNull()?.time?.substringBefore('T') ?: weather.daily.firstOrNull()?.date ?: return null
        val tomorrow = weather.daily.firstOrNull { it.date > today } ?: return null
        val low = tomorrow.tempMin.takeIf { !it.isNaN() } ?: return null
        return if (low < BELOW_C) low.roundToInt() else null
    }

    /** Same evening window as the preview: the hour has come, it has not gone out today. */
    fun isDue(hourNow: Int, eveningHour: Int, alreadySentToday: Boolean, refreshMinutes: Long = 30): Boolean =
        EveningPreview.isDue(hourNow, eveningHour, alreadySentToday, refreshMinutes)
}

/**
 * The warm counterpart: tomorrow's high at or above the user's own high-temperature threshold (the same one as the
 * "it is hot now" alert), told the evening before so there is time to plan: water, shade, windows open in the morning.
 */
object HeatTomorrow {

    /** Tomorrow's forecast high, rounded, when it reaches [thresholdC]; null otherwise (and when there is no tomorrow). */
    fun highIfHot(weather: WeatherApi.WeatherData, thresholdC: Double): Int? {
        val today = weather.hourly.firstOrNull()?.time?.substringBefore('T') ?: weather.daily.firstOrNull()?.date ?: return null
        val tomorrow = weather.daily.firstOrNull { it.date > today } ?: return null
        val high = tomorrow.tempMax.takeIf { !it.isNaN() } ?: return null
        return if (high >= thresholdC) kotlin.math.round(high).toInt() else null
    }
}

/** The wind counterpart: tomorrow's strongest gust at or above the user's own gust threshold, told the evening before. */
object WindTomorrow {

    /** Tomorrow's strongest gust, rounded, when it reaches [thresholdKmh]; null otherwise (and when there is no tomorrow). */
    fun gustIfStrong(weather: WeatherApi.WeatherData, thresholdKmh: Double): Int? {
        val today = weather.hourly.firstOrNull()?.time?.substringBefore('T') ?: weather.daily.firstOrNull()?.date ?: return null
        val tomorrow = weather.daily.firstOrNull { it.date > today } ?: return null
        val gust = tomorrow.windGustMaxKmh.takeIf { !it.isNaN() } ?: return null
        return if (gust >= thresholdKmh) kotlin.math.round(gust).toInt() else null
    }
}

/** Thunderstorm in tomorrow's forecast (WMO codes 95, 96, 99), told the evening before. */
object StormTomorrow {
    fun isStorm(code: Int) = code == 95 || code == 96 || code == 99

    /** True when tomorrow's day code is a thunderstorm; false when it is not, and when there is no tomorrow. */
    fun expected(weather: WeatherApi.WeatherData): Boolean {
        val today = weather.hourly.firstOrNull()?.time?.substringBefore('T') ?: weather.daily.firstOrNull()?.date ?: return false
        val tomorrow = weather.daily.firstOrNull { it.date > today } ?: return false
        return isStorm(tomorrow.weatherCode)
    }
}

/**
 * Quiet hours: a night window in which the alerts about the day, the weather ahead and the user's own thresholds wait.
 * Rain about to fall, storms and official warnings still get through (see WeatherNotifier.evaluate), and what waits is
 * not lost: the conditions are looked at again on every refresh, so it is said once the window is over.
 */
object QuietHours {
    /**
     * The hour the "tomorrow" warnings and the evening preview go out. Normally [eveningHour]; when quiet hours are on and
     * that hour falls inside them, the last hour before they begin, so the warning is said while it is still useful
     * instead of being skipped for the day.
     */
    fun eveningHourFor(eveningHour: Int, quietEnabled: Boolean, from: Int, to: Int): Int =
        if (quietEnabled && isQuiet(eveningHour, from, to)) Math.floorMod(from - 1, 24) else eveningHour

    /** Whether [hour] (0-23) falls in the window from [from] to [to], which may run past midnight; from == to means never. */
    fun isQuiet(hour: Int, from: Int, to: Int): Boolean = when {
        from == to -> false
        from < to -> hour in from until to
        else -> hour >= from || hour < to
    }
}

/**
 * Fog this morning: two or more foggy hours (WMO 45, 48) between now and [UNTIL_HOUR], told once at the start of the
 * morning so there is time to leave earlier or slower. [from]..[to) is the foggy stretch, as local hours.
 */
object FogMorning {
    const val FROM_HOUR = 3
    const val UNTIL_HOUR = 10
    const val MIN_HOURS = 2

    fun window(hours: List<WeatherApi.HourlyEntry>, nowHour: Int): IntRange? {
        if (nowHour !in FROM_HOUR until UNTIL_HOUR) return null
        val first = hours.firstOrNull()?.time?.substringBefore('T') ?: return null
        val foggy = hours.filter { it.time.substringBefore('T') == first && (it.weatherCode == 45 || it.weatherCode == 48) }
            .mapNotNull { it.time.substringAfter('T', "").take(2).toIntOrNull() }
            .filter { it in nowHour until UNTIL_HOUR }
            .sorted()
        if (foggy.size < MIN_HOURS) return null
        return foggy.first()..(foggy.last() + 1)
    }
}

/** Pollen the user chose to hear about: [mask] has bit `ordinal` set for each chosen species; 0 means none. */
object PollenAlert {
    fun chosen(mask: Int): Set<Pollen.Species> = Pollen.Species.entries.filter { mask and (1 shl it.ordinal) != 0 }.toSet()

    /** The chosen kind that is furthest over its line, or null: nothing chosen, nothing high, or no reading. */
    fun top(reading: WeatherApi.PollenReading?, mask: Int): Pollen.Hit? {
        val picked = chosen(mask)
        if (reading == null || picked.isEmpty()) return null
        return Pollen.Species.entries
            .filter { it in picked }
            .mapNotNull { sp ->
                val n = Pollen.count(reading, sp)
                if (n.isNaN() || n < sp.highFrom) null else Triple(sp, n, n / sp.highFrom)
            }
            .maxByOrNull { it.third }
            ?.let { (sp, n, ratio) -> Pollen.Hit(sp, Math.round(n).toInt(), veryHigh = ratio >= Pollen.VERY_HIGH_FACTOR) }
    }
}
