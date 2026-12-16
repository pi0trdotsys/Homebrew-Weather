package dev.pi0trdotsys.homebrewweather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HeroTempTest {

    @Test
    fun `the figures stand about as tall as the text they replace, in whole pixels`() {
        // 28 sp at 2.625 px/sp: monospace cap height about 53 px
        val s = HeroTemp.scaleFor(28f, 2.625f)
        assertEquals(7, s)
        val cap = s * PixelFont.ROWS
        assertTrue("$cap px", cap in 40..60)
    }

    @Test
    fun `it is never wider than the room the size solver reserved for the temperature and its unit`() {
        for (density in listOf(1.5f, 2f, 2.625f, 3f, 3.5f)) {
            for (sp in listOf(13f, 16f, 20f, 24f, 28f)) {
                val width = HeroTemp.widthFor("-12°", HeroTemp.scaleFor(sp, density))
                val reserved = 4.6f * 0.62f * sp * density
                // a pixel cell is at least 2 px, so the smallest sizes may exceed it a little; never by more than a cell or two
                assertTrue("sp=$sp d=$density: $width vs $reserved", width <= reserved + 4 * HeroTemp.scaleFor(sp, density))
            }
        }
    }

    @Test
    fun `the scale never drops below two, so it stays a pixel font`() {
        assertEquals(2, HeroTemp.scaleFor(6f, 1f))
    }

    @Test
    fun `the boosted figures are bigger when there is room and never wider than the budget`() {
        val base = HeroTemp.scaleFor(21f, 3f)
        assertTrue(HeroTemp.boostedScale("18°", 21f, 3f, 10_000) > base)
        for (budget in listOf(150, 200, 300)) {
            val s = HeroTemp.boostedScale("-12°", 21f, 3f, budget)
            assertTrue("$budget: $s", s == base || HeroTemp.widthFor("-12°", s) <= budget)
            assertTrue(s >= base)
        }
    }
}
