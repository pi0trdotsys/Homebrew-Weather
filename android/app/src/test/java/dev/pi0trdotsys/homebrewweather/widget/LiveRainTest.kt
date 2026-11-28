package dev.pi0trdotsys.homebrewweather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveRainTest {

    private val city = WidgetCity(51.1, 17.03, "Wrocław", false)
    private val other = WidgetCity(50.06, 19.94, "Kraków", false)

    // 12:05 local at UTC+1.
    private val now: Long = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm", java.util.Locale.US)
        .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
        .parse("2026-11-18T12:05")!!.time - 3_600_000L

    private fun forecast(vararg mm: Double): WeatherApi.WeatherData {
        val times = listOf("12:00", "12:15", "12:30", "12:45", "13:00", "13:15", "13:30", "13:45")
        return WeatherApi.WeatherData(
            isDay = true, currentWeatherCode = 3, currentTemperature = 10.0,
            daily = emptyList(), utcOffsetSeconds = 3600,
            nowcast = mm.mapIndexed { i, v -> RainNowcast.Step("2026-11-18T${times[i]}", v) },
            hourly = listOf(WeatherApi.HourlyEntry("2026-11-18T12:00", 0, 3)),
        )
    }

    private fun source(c: WidgetCity, w: WeatherApi.WeatherData, ageMin: Long = 5) =
        LiveNotifications.Source(c, w, now - ageMin * 60_000L)

    @Test
    fun `nothing to say on a dry forecast`() {
        assertNull(LiveNotifications.LiveRain.choose(listOf(source(city, forecast(0.0, 0.0, 0.0, 0.0, 0.0))), now))
    }

    @Test
    fun `rain coming counts down to its start`() {
        // 12:05 now; the 12:30 step is the first wet one: 25 minutes.
        val plan = LiveNotifications.LiveRain.choose(listOf(source(city, forecast(0.0, 0.0, 1.0, 1.0, 0.0))), now)!!
        assertFalse(plan.ongoing)
        assertEquals(25, plan.minutes)
        assertEquals(now + 25 * 60_000L, plan.targetMillis)
        assertEquals("Wrocław", plan.city.name)
    }

    @Test
    fun `rain falling now counts down to its end`() {
        val plan = LiveNotifications.LiveRain.choose(listOf(source(city, forecast(1.0, 1.0, 0.0, 0.0, 0.0))), now)!!
        assertTrue(plan.ongoing)
        assertEquals(25, plan.minutes)
    }

    @Test
    fun `rain that never stops in the data has no end to count to`() {
        val plan = LiveNotifications.LiveRain.choose(listOf(source(city, forecast(1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0))), now)!!
        assertTrue(plan.ongoing)
        assertNull(plan.minutes)
        assertNull(plan.targetMillis)
    }

    @Test
    fun `rain more than an hour away is left to the hourly window`() {
        val late = forecast(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0)
        // The first wet step is 13:45: 100 minutes away.
        assertNull(LiveNotifications.LiveRain.choose(listOf(source(city, late)), now))
    }

    @Test
    fun `a place where it rains now beats one where it will`() {
        val soon = source(other, forecast(0.0, 1.0, 1.0, 0.0, 0.0))
        val wet = source(city, forecast(1.0, 1.0, 0.0, 0.0, 0.0))
        assertEquals("Wrocław", LiveNotifications.LiveRain.choose(listOf(soon, wet), now)!!.city.name)
    }

    @Test
    fun `of two coming rains the nearer is shown`() {
        val near = source(other, forecast(0.0, 1.0, 1.0, 0.0, 0.0))
        val far = source(city, forecast(0.0, 0.0, 0.0, 1.0, 1.0))
        assertEquals("Kraków", LiveNotifications.LiveRain.choose(listOf(far, near), now)!!.city.name)
    }

    @Test
    fun `an old forecast no longer says when it starts`() {
        assertNull(LiveNotifications.LiveRain.choose(listOf(source(city, forecast(0.0, 0.0, 1.0, 1.0, 0.0), ageMin = 60)), now))
        assertNotNull(LiveNotifications.LiveRain.choose(listOf(source(city, forecast(0.0, 0.0, 1.0, 1.0, 0.0), ageMin = 30)), now))
    }

    @Test
    fun `the card is worded in both languages`() {
        val coming = LiveNotifications.LiveRain.choose(listOf(source(city, forecast(0.0, 0.0, 1.0, 1.0, 0.0))), now)!!
        assertEquals("Deszcz za ok. 25 min", LiveNotifications.LiveRain.title(coming, PlTexts))
        assertEquals("Rain in about 25 min", LiveNotifications.LiveRain.title(coming, EnTexts))
        val falling = LiveNotifications.LiveRain.choose(listOf(source(city, forecast(1.0, 1.0, 0.0, 0.0, 0.0))), now)!!
        assertEquals("Pada, koniec za ok. 25 min", LiveNotifications.LiveRain.title(falling, PlTexts))
        assertEquals("Raining, ends in about 25 min", LiveNotifications.LiveRain.title(falling, EnTexts))
        val endless = LiveNotifications.LiveRain.choose(listOf(source(city, forecast(1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0))), now)!!
        assertEquals("Pada", LiveNotifications.LiveRain.title(endless, PlTexts))
        assertEquals("Raining", LiveNotifications.LiveRain.title(endless, EnTexts))
    }

    @Test
    fun `the amount is said only when it is worth it, with the language's decimal mark`() {
        val plan = LiveNotifications.LiveRain.Plan(city, false, 10, now, 1.24)
        assertEquals("Wrocław · ok. 1,2 mm", LiveNotifications.LiveRain.body(plan, PlTexts))
        assertEquals("Wrocław · about 1.2 mm", LiveNotifications.LiveRain.body(plan, EnTexts))
        assertEquals("Wrocław", LiveNotifications.LiveRain.body(plan.copy(totalMm = 0.2), PlTexts))
    }

    @Test
    fun `the status bar number has no unit and uses the font's minus`() {
        assertEquals("18", LiveNotifications.StatusBarTemperature.iconText(18.4))
        assertEquals("–3", LiveNotifications.StatusBarTemperature.iconText(-3.2))
        assertEquals("--", LiveNotifications.StatusBarTemperature.iconText(Double.NaN))
    }
}
