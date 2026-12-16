package dev.pi0trdotsys.homebrewweather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OutfitTest {
    @Test
    fun `the steps follow how it feels`() {
        assertEquals(Outfit.Level.WINTER, Outfit.forFeels(-8.0))
        assertEquals(Outfit.Level.COAT, Outfit.forFeels(2.0))
        assertEquals(Outfit.Level.JACKET, Outfit.forFeels(10.0))
        assertEquals(Outfit.Level.LAYER, Outfit.forFeels(15.0))
        assertEquals(Outfit.Level.TSHIRT, Outfit.forFeels(22.0))
        assertEquals(Outfit.Level.LIGHT, Outfit.forFeels(28.0))
    }

    @Test
    fun `wind makes the day feel colder, calm does not`() {
        assertEquals(Outfit.Level.TSHIRT, Outfit.forDay(14.0, 24.0))
        assertEquals(Outfit.Level.LAYER, Outfit.forDay(14.0, 24.0, gustMax()))
        assertEquals(Outfit.Level.TSHIRT, Outfit.forDay(14.0, 24.0, 15.0))
    }

    private fun gustMax() = 60.0

    @Test
    fun `every level has words in both languages`() {
        for (l in Outfit.Level.entries) {
            assertTrue(PlTexts.outfit(l).isNotBlank())
            assertTrue(EnTexts.outfit(l).isNotBlank())
        }
    }

    @Test
    fun `the evening line says warmer or colder only when it is worth it`() {
        assertEquals("jutro o 6° chłodniej", PlTexts.tomorrowColder(6))
        assertEquals("run 7–9", EnTexts.bestWindow(Activity.RUN, 7, 9))
    }
}
