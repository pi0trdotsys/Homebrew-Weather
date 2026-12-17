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

    @Test
    fun `strong wind tomorrow is announced from the user's gust threshold`() {
        val w = WeatherApi.WeatherData(
            isDay = true, currentWeatherCode = 3, currentTemperature = 10.0,
            daily = listOf(
                WeatherApi.DailyEntry("2026-10-10", 3, 12.0, 6.0, 0, windGustMaxKmh = 30.0),
                WeatherApi.DailyEntry("2026-10-11", 3, 11.0, 6.0, 0, windGustMaxKmh = 68.4),
            ),
        )
        assertEquals(68, WindTomorrow.gustIfStrong(w, 60.0))
        assertNull(WindTomorrow.gustIfStrong(w, 70.0))
        assertTrue(PlTexts.windTomorrow("Opole", 68).contains("68 km/h"))
        assertTrue(EnTexts.windTomorrow("Opole", 68).contains("Opole"))
    }

    @Test
    fun `no two alerts of a place share a notification id`() {
        // every "scope * 100 + N" in the notifier, grouped by N with the channel it posts to: the same N may be reused only by
        // the alerts that deliberately replace one another (rain soon and rain stop), never by two different ones
        val src = java.io.File("src/main/java/dev/pi0trdotsys/homebrewweather/widget/WeatherNotifier.kt").readText()
        val byId = Regex("scope \\* 100 \\+ (\\d+), (CHANNEL_[A-Z_]+)").findAll(src)
            .groupBy({ it.groupValues[1].toInt() }, { it.groupValues[2] })
        for ((id, channels) in byId) {
            if (id > 15) assertEquals("id $id is used once", 1, channels.size)
        }
        assertTrue("the tomorrow warnings kept off 14 and 15", byId[14].orEmpty().none { it == "CHANNEL_TEMP_EXTREME" })
        assertTrue("the tomorrow warnings kept off 15", byId[15].orEmpty().none { it == "CHANNEL_TEMP_EXTREME" })
    }

    @Test
    fun `a storm tomorrow is announced, a storm today is not`() {
        fun w(todayCode: Int, tomorrowCode: Int) = WeatherApi.WeatherData(
            isDay = true, currentWeatherCode = 0, currentTemperature = 20.0,
            daily = listOf(
                WeatherApi.DailyEntry("2026-07-16", todayCode, 24.0, 15.0, 0),
                WeatherApi.DailyEntry("2026-07-17", tomorrowCode, 24.0, 15.0, 0),
            ),
        )
        assertTrue(StormTomorrow.expected(w(0, 95)))
        assertTrue(StormTomorrow.expected(w(0, 99)))
        assertTrue(!StormTomorrow.expected(w(95, 3)))
        assertTrue(!StormTomorrow.expected(w(0, 61)))
        assertTrue(PlTexts.stormTomorrow("Opole").contains("Opole"))
        assertTrue(EnTexts.stormTomorrow("Opole").contains("thunderstorm"))
    }

    @Test
    fun `quiet hours wrap past midnight and an empty window is never quiet`() {
        assertTrue(QuietHours.isQuiet(23, 22, 7))
        assertTrue(QuietHours.isQuiet(3, 22, 7))
        assertTrue(!QuietHours.isQuiet(7, 22, 7))
        assertTrue(!QuietHours.isQuiet(12, 22, 7))
        assertTrue(QuietHours.isQuiet(13, 12, 14))
        assertTrue(!QuietHours.isQuiet(14, 12, 14))
        assertTrue(!QuietHours.isQuiet(5, 8, 8))
    }
}
