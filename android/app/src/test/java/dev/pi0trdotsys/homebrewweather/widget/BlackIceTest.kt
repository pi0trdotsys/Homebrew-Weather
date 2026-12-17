package dev.pi0trdotsys.homebrewweather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BlackIceTest {
    private fun h(hour: Int, temp: Double, mm: Double = 0.0, code: Int = 3) = WeatherApi.HourlyEntry(
        time = String.format("2026-12-17T%02d:00", hour), precipitationProbability = 0, weatherCode = code,
        temperature = temp, isDay = hour in 8..16, precipitationMm = mm,
    )

    @Test
    fun `rain then a freeze within hours is black ice`() {
        val hours = listOf(h(16, 3.0, 1.0, 61), h(17, 2.0), h(18, 1.0), h(19, -1.0), h(20, -2.0))
        assertEquals(19, BlackIce.risk(hours))
    }

    @Test
    fun `freezing rain is ice at once`() {
        assertEquals(18, BlackIce.risk(listOf(h(17, 1.0), h(18, 0.5, 0.5, 66))))
    }

    @Test
    fun `a dry freeze, a warm rain and snow are not black ice`() {
        assertNull(BlackIce.risk(listOf(h(16, -3.0), h(17, -4.0), h(18, -5.0))))
        assertNull(BlackIce.risk(listOf(h(16, 8.0, 2.0, 61), h(17, 7.0), h(18, 6.0))))
        assertNull(BlackIce.risk(listOf(h(16, -1.0, 1.0, 73), h(17, -2.0), h(18, -3.0))))
    }

    @Test
    fun `a freeze too long after the rain is out of range`() {
        val hours = listOf(h(6, 4.0, 1.0, 61)) + (7..12).map { h(it, 3.0) } + listOf(h(13, -2.0))
        assertNull(BlackIce.risk(hours))
    }

    @Test
    fun `laundry is offered in the morning only`() {
        val sunny = (9..17).map { WeatherApi.HourlyEntry(String.format("2026-12-17T%02d:00", it), 0, 0, 20.0, true, 0.0, 5.0) }
        assertNotNull(LaundryToday.window(sunny, 8))
        assertNull(LaundryToday.window(sunny, 14))
        assertNull(LaundryToday.window(sunny, 5))
    }
}
