package dev.pi0trdotsys.homebrewweather.widget

import kotlin.math.cos
import kotlin.math.floor

/**
 * The moon, and whether tonight is a good one for looking up.
 *
 * The phase is the standard mean-synodic-month estimate from a known new moon (2000-01-06 18:14 UTC): good to about a
 * day, which is all "full moon" or "dark sky" needs. Stargazing is the combination worth a line: it is dark, the
 * sky is forecast clear for the next few hours, and the moon is little more than a sliver.
 */
object NightSky {

    private const val SYNODIC_DAYS = 29.530588853
    private const val NEW_MOON_2000_MS = 947_182_440_000L // 2000-01-06T18:14:00Z

    /** Age of the moon in days since the last new moon, 0 until [SYNODIC_DAYS]. */
    fun age(epochMs: Long): Double {
        val days = (epochMs - NEW_MOON_2000_MS) / 86_400_000.0
        return days - floor(days / SYNODIC_DAYS) * SYNODIC_DAYS
    }

    /** How much of the disc is lit, 0.0 (new) to 1.0 (full). */
    fun illumination(epochMs: Long): Double = (1 - cos(2 * Math.PI * age(epochMs) / SYNODIC_DAYS)) / 2

    enum class Phase { NEW, FULL, OTHER }

    /** New or full within about a day, else other. */
    fun phase(epochMs: Long): Phase {
        val a = age(epochMs)
        return when {
            a < 1.0 || a > SYNODIC_DAYS - 1.0 -> Phase.NEW
            a in (SYNODIC_DAYS / 2 - 1.0)..(SYNODIC_DAYS / 2 + 1.0) -> Phase.FULL
            else -> Phase.OTHER
        }
    }

    /** The moon is thin enough for the sky to be dark. */
    const val DARK_BELOW = 0.30

    /** How many of the coming hours must be forecast clear. */
    const val CLEAR_HOURS = 3

    /**
     * Whether tonight is worth looking up: dark now, the current sky clear or mostly clear, the next [CLEAR_HOURS] hours too,
     * and the moon below [DARK_BELOW].
     */
    fun stargazing(weather: WeatherApi.WeatherData, nowMs: Long): Boolean {
        if (weather.isDay) return false
        if (Wmo.wmoToKind(weather.currentWeatherCode) !in CLEAR_KINDS) return false
        if (illumination(nowMs) >= DARK_BELOW) return false
        val next = weather.hourly.take(CLEAR_HOURS)
        if (next.size < CLEAR_HOURS) return false
        return next.all { it.isDay != true && Wmo.wmoToKind(it.weatherCode) in CLEAR_KINDS }
    }

    private val CLEAR_KINDS = setOf("sun", "partly")
}
