package dev.pi0trdotsys.homebrewweather.widget

/**
 * The warm light around sunrise and sunset, as a number from 0 (none) to 1 (the sun on the horizon): a triangle that
 * reaches 1 at the event and falls to 0 [WINDOW_MIN] minutes either side. The live background paints a warm band along
 * the bottom with it, so the widget turns orange as the day ends without any new data.
 */
object GoldenHour {

    const val WINDOW_MIN = 45

    private fun minutes(iso: String): Int? {
        val t = iso.substringAfter('T', "")
        val h = t.take(2).toIntOrNull() ?: return null
        val m = t.drop(3).take(2).toIntOrNull() ?: return null
        return h * 60 + m
    }

    /** [localNow], [sunrise] and [sunset] are local "2026-12-16T15:34" strings of the same day; null sun times give 0. */
    fun strength(localNow: String, sunrise: String?, sunset: String?): Float {
        val now = minutes(localNow) ?: return 0f
        if (sunrise != null && sunrise.substringBefore('T') != localNow.substringBefore('T')) return 0f
        val best = listOfNotNull(sunrise, sunset).mapNotNull(::minutes).maxOfOrNull { event ->
            (1f - Math.abs(now - event).toFloat() / WINDOW_MIN).coerceIn(0f, 1f)
        }
        return best ?: 0f
    }

    fun forWeather(weather: WeatherApi.WeatherData, nowMillis: Long): Float {
        val today = weather.daily.firstOrNull() ?: return 0f
        val offset = weather.utcOffsetSeconds ?: return 0f
        return strength(WeatherApi.localMinuteIso(nowMillis, offset), today.sunrise, today.sunset)
    }
}
