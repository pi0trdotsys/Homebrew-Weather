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
