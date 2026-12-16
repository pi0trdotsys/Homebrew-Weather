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

    @Test
    fun `a hot tomorrow is announced from the user's own threshold`() {
        val w = WeatherApi.WeatherData(
            isDay = true, currentWeatherCode = 0, currentTemperature = 20.0,
            daily = listOf(
                WeatherApi.DailyEntry("2026-07-16", 0, 24.0, 15.0, 0),
                WeatherApi.DailyEntry("2026-07-17", 0, 33.6, 18.0, 0),
            ),
        )
        assertEquals(34, HeatTomorrow.highIfHot(w, 30.0))
        assertEquals(34, HeatTomorrow.highIfHot(w, 33.6))
        assertNull(HeatTomorrow.highIfHot(w, 35.0))
        assertTrue(PlTexts.heatTomorrow("Opole", 34).contains("34°"))
        assertTrue(EnTexts.heatTomorrow("Opole", 34).contains("Opole"))
    }
}
