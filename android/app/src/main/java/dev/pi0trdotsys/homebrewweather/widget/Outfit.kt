package dev.pi0trdotsys.homebrewweather.widget

/**
 * What to put on, from how it feels: one of a few steps, so a glance can say "jacket" rather than a number. The reference is
 * the temperature you will actually stand in (the day's feels-like, or the mean of its range) with a nudge for wind.
 */
object Outfit {

    enum class Level { WINTER, COAT, JACKET, LAYER, TSHIRT, LIGHT }

    /** Each wind step of this many km/h above [WIND_FROM_KMH] feels about a degree colder. */
    const val WIND_FROM_KMH = 20.0
    private const val WIND_STEP_KMH = 10.0

    fun forFeels(feelsC: Double): Level = when {
        feelsC <= -5 -> Level.WINTER
        feelsC <= 5 -> Level.COAT
        feelsC <= 12 -> Level.JACKET
        feelsC <= 18 -> Level.LAYER
        feelsC <= 24 -> Level.TSHIRT
        else -> Level.LIGHT
    }

    /** The level for a day running from [minC] to [maxC] with [gustKmh] at worst; the daytime leans on the warmer end. */
    fun forDay(minC: Double, maxC: Double, gustKmh: Double = Double.NaN): Level {
        val reference = minC * 0.35 + maxC * 0.65
        val wind = if (gustKmh.isNaN() || gustKmh <= WIND_FROM_KMH) 0.0 else (gustKmh - WIND_FROM_KMH) / WIND_STEP_KMH
        return forFeels(reference - wind)
    }

    /** The level for right now, from the feels-like temperature when the forecast has it. */
    fun now(weather: WeatherApi.WeatherData): Level? {
        val feels = weather.apparentTemperature.takeIf { !it.isNaN() } ?: weather.currentTemperature.takeIf { !it.isNaN() } ?: return null
        return forFeels(feels)
    }
}
