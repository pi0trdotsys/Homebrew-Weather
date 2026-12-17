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

    private fun fogHour(hour: Int, code: Int = 45) = WeatherApi.HourlyEntry(
        String.format("2026-12-18T%02d:00", hour), 0, code, 2.0, hour in 8..16, 0.0,
    )

    @Test
    fun `morning fog needs two foggy hours before ten`() {
        val hours = listOf(fogHour(4, 3), fogHour(5, 3), fogHour(6), fogHour(7, 48), fogHour(8, 3), fogHour(9, 3))
        assertEquals(6..8, FogMorning.window(hours, 5))
        assertNull(FogMorning.window(hours, 12))
        assertNull(FogMorning.window(listOf(fogHour(6), fogHour(7, 3)), 5))
        assertNull(FogMorning.window(hours, 2))
    }

    @Test
    fun `the evening hour moves before quiet hours instead of falling into them`() {
        assertEquals(21, QuietHours.eveningHourFor(23, true, 22, 7))
        assertEquals(20, QuietHours.eveningHourFor(20, true, 22, 7))
        assertEquals(23, QuietHours.eveningHourFor(23, false, 22, 7))
        // quiet from midnight: the hour before is 23
        assertEquals(23, QuietHours.eveningHourFor(1, true, 0, 7))
    }

    @Test
    fun `only the chosen pollen counts`() {
        val r = WeatherApi.PollenReading(birch = 200.0, grass = 10.0, alder = 60.0)
        val birchBit = 1 shl Pollen.Species.BIRCH.ordinal
        val grassBit = 1 shl Pollen.Species.GRASS.ordinal
        assertEquals(Pollen.Species.BIRCH, PollenAlert.top(r, birchBit or grassBit)?.species)
        assertNull(PollenAlert.top(r, grassBit))
        assertNull(PollenAlert.top(r, 0))
        assertNull(PollenAlert.top(null, birchBit))
        assertEquals(setOf(Pollen.Species.BIRCH, Pollen.Species.GRASS), PollenAlert.chosen(birchBit or grassBit))
    }

    @Test
    fun `a heavy core moving towards the place is found among lighter rain`() {
        val g = RadarBackdrop.GRID
        fun cells(coreX: Int): IntArray {
            val c = IntArray(g * g)
            for (y in 10 until 22) for (x in 0 until 20) c[y * g + x] = 1 // a wide band of ordinary rain, still
            for (y in 15..17) for (x in coreX..coreX + 2) c[y * g + x] = 2 // a heavy core on its way east
            return c
        }
        val older = RadarNowcast.heavyOnly(cells(3))
        val newer = RadarNowcast.heavyOnly(cells(6))
        assertEquals(9, older.sum())
        val shift = RadarNowcast.shift(older, newer, RadarNowcast.MIN_HEAVY_CELLS)
        assertEquals(3 to 0, shift)
        val minutes = RadarNowcast.minutesUntilRain(newer, shift!!)
        assertNotNull(minutes)
        assertEquals(true, minutes!! <= 60)
    }
}
