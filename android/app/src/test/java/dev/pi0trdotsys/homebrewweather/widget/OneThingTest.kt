package dev.pi0trdotsys.homebrewweather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OneThingTest {

    @Test
    fun `a short sentence gets the big type on one line, a long one wraps to two`() {
        val one = OneThingLayout.fit("deszcz", 300, 60)!!
        assertEquals(1, one.lines.size)
        val two = OneThingLayout.fit("weź parasol, deszcz około 17", 300, 60)!!
        assertEquals(2, two.lines.size)
        assertTrue(two.scale >= 1)
        assertTrue(one.scale >= two.scale)
    }

    @Test
    fun `the laid out text never exceeds the box`() {
        for (text in listOf("pochmurno", "weź parasol, deszcz około 17", "Ostrzeżenie IMGW, 2. stopnia: silny wiatr")) {
            for ((w, h) in listOf(280 to 70, 400 to 80, 150 to 150)) {
                val f = OneThingLayout.fit(text, w, h) ?: continue
                assertTrue("$text $w", f.lines.maxOf { PixelFont.widthUnits(it) } * f.scale <= w)
                val used = f.lines.size * PixelFont.ROWS * f.scale + (f.lines.size - 1) * OneThingLayout.GAP_ROWS * f.scale
                assertTrue("$text $h", used <= h)
            }
        }
    }

    @Test
    fun `words are never split and nothing fits in a box too small`() {
        val f = OneThingLayout.fit("upał dzisiaj do 31", 400, 70)!!
        assertEquals("upał dzisiaj do 31", f.lines.joinToString(" "))
        assertNull(OneThingLayout.fit("deszcz", 3, 3))
        assertNull(OneThingLayout.fit("   ", 100, 100))
    }

    @Test
    fun `an umbrella sentence names the hour`() {
        assertEquals("weź parasol, deszcz około 17", PlTexts.umbrellaAt(17))
        assertTrue(EnTexts.umbrellaAt(17).contains("17"))
        assertTrue(PlTexts.oneHot(33).contains("33"))
        assertTrue(EnTexts.oneFrost(-12).contains("-12"))
    }

    @Test
    fun `every sentence the picker can say is drawable in the pixel font`() {
        val chars = (PlTexts.umbrellaAt(17) + PlTexts.oneHot(33) + PlTexts.oneFrost(-12) + EnTexts.umbrellaAt(17) + EnTexts.oneHot(33) + EnTexts.oneFrost(-12))
        // the font has no glyph for these: they would draw as a placeholder box
        assertNotNull(chars)
        assertTrue(chars.none { it in "'\"?;" })
    }
}
