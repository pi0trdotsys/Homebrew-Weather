package dev.pi0trdotsys.homebrewweather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TravelNoteTest {
    private val home = WidgetCity(51.1079, 17.0385, "Wrocław")
    private val work = WidgetCity(51.2, 17.1, "Oleśnica")
    private val away = WidgetCity(41.9, 12.5, "Rzym")
    private val live = WidgetCity(50.0, 19.9, "Kraków", isLive = true)

    @Test
    fun `the distance is about right`() {
        assertEquals(1080.0, TravelNote.distanceKm(home, away), 40.0)
        assertTrue(TravelNote.distanceKm(home, work) < 20)
    }

    @Test
    fun `home is reported only while the shown place is far from it`() {
        assertNull(TravelNote.homeFor(Places.State(listOf(home, work), 1)))
        assertEquals(home, TravelNote.homeFor(Places.State(listOf(home, away), 1)))
        // Kraków is about 270 km from Wrocław: far enough to count
        assertEquals(home, TravelNote.homeFor(Places.State(listOf(home, live), 1)))
        assertNull(TravelNote.homeFor(Places.State(listOf(home), 0)))
        assertNull(TravelNote.homeFor(Places.State.EMPTY))
    }

    @Test
    fun `a live place is never taken for home`() {
        // standing in Rome (the second place), the live one is not "home": the fixed place Rome is skipped as current
        assertNull(TravelNote.homeFor(Places.State(listOf(live, away), 1)))
        assertEquals(away, TravelNote.homeFor(Places.State(listOf(live, away), 0)))
    }

    @Test
    fun `the readout says dom and the rounded temperature, or nothing without one`() {
        val r = TravelNote.readout(home, 7.6, PlTexts)
        assertNotNull(r)
        assertEquals("dom 8°", r!!.value)
        assertNull(TravelNote.readout(home, Double.NaN, PlTexts))
        assertTrue(EnTexts.homeAt("Wrocław", 8).contains("Wrocław"))
    }
}
