package dev.pi0trdotsys.homebrewweather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FrostTomorrowTest {
    private fun weather(tomorrowMin: Double) = WeatherApi.WeatherData(
        isDay = true, currentWeatherCode = 3, currentTemperature = 4.0,
        daily = listOf(
            WeatherApi.DailyEntry("2026-12-16", 3, 5.0, 1.0, 10),
            WeatherApi.DailyEntry("2026-12-17", 3, 3.0, tomorrowMin, 10),
        ),
    )

    @Test
    fun `a night below zero is announced with its rounded low`() {
        assertEquals(-3, FrostTomorrow.lowIfFrost(weather(-2.6)))
        assertEquals(-1, FrostTomorrow.lowIfFrost(weather(-0.6)))
    }

    @Test
    fun `zero or above is no frost`() {
        assertNull(FrostTomorrow.lowIfFrost(weather(0.0)))
        assertNull(FrostTomorrow.lowIfFrost(weather(2.0)))
        assertNull(FrostTomorrow.lowIfFrost(weather(Double.NaN)))
    }

    @Test
    fun `it goes out in the evening window, once a day`() {
        assertTrue(FrostTomorrow.isDue(hourNow = 19, eveningHour = 19, alreadySentToday = false))
        assertFalse(FrostTomorrow.isDue(hourNow = 19, eveningHour = 19, alreadySentToday = true))
        assertFalse(FrostTomorrow.isDue(hourNow = 10, eveningHour = 19, alreadySentToday = false))
    }

    @Test
    fun `the words name the place and the low`() {
        assertTrue(PlTexts.frostTomorrow("Opole", -4).contains("-4°"))
        assertTrue(EnTexts.frostTomorrow("Opole", -4).contains("Opole"))
    }
}
