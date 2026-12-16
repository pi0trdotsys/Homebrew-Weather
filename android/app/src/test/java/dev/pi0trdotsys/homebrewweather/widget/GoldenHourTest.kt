package dev.pi0trdotsys.homebrewweather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GoldenHourTest {
    private val rise = "2026-12-16T07:42"
    private val set = "2026-12-16T15:34"

    @Test
    fun `full at the event, fading to nothing 45 minutes either side`() {
        assertEquals(1f, GoldenHour.strength("2026-12-16T15:34", rise, set), 0.001f)
        assertEquals(0.5f, GoldenHour.strength("2026-12-16T15:11", rise, set), 0.03f)
        assertEquals(0f, GoldenHour.strength("2026-12-16T16:20", rise, set), 0.001f)
        assertEquals(0f, GoldenHour.strength("2026-12-16T12:00", rise, set), 0.001f)
        assertTrue(GoldenHour.strength("2026-12-16T07:30", rise, set) > 0.5f)
    }

    @Test
    fun `no sun times or another day means no glow`() {
        assertEquals(0f, GoldenHour.strength("2026-12-16T15:34", null, null), 0f)
        assertEquals(0f, GoldenHour.strength("2026-12-17T15:34", rise, set), 0f)
    }

    @Test
    fun `the band is warm, bottom-up and fades as it rises`() {
        val m = WidgetScene.glow(60, 40, 1f)
        assertTrue(m.all { it.tone == 1 })
        assertEquals(39, m.first().y)
        assertTrue(m.first().alpha > m.last().alpha)
        assertTrue(WidgetScene.glow(60, 40, 0f).isEmpty())
        assertTrue(WidgetScene.glow(60, 40, 1f).size > WidgetScene.glow(60, 40, 0.2f).size)
    }
}
