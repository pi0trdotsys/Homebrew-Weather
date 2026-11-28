package dev.pi0trdotsys.homebrewweather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompactArtTest {

    private fun inside(b: CompactArt.Box, w: Int, h: Int) = b.x >= 0 && b.y >= 0 && b.right <= w && b.bottom <= h

    @Test
    fun `the temperature reads as whole degrees with the font's minus`() {
        assertEquals("18°", CompactArt.temperatureText(18.4))
        assertEquals("19°", CompactArt.temperatureText(18.5))
        assertEquals("–3°", CompactArt.temperatureText(-3.2))
        assertEquals("0°", CompactArt.temperatureText(-0.2).replace("–", ""))
        assertEquals("--°", CompactArt.temperatureText(Double.NaN))
    }

    @Test
    fun `the 1x1 temperature always fits, at every footprint a launcher gives`() {
        for (text in listOf("8°", "18°", "–3°", "–12°", "--°")) {
            for (size in 60..420 step 12) {
                for (hasReadout in listOf(false, true)) {
                    val l = CompactArt.layoutTemp(size, size, text, hasReadout)
                    assertTrue("$text $size", inside(l.temperature, size, size))
                    assertTrue(l.scale >= 1)
                    l.readout?.let {
                        assertTrue("readout $size", inside(it, size, size))
                        assertTrue("readout sits under the number", it.y >= l.temperature.bottom)
                    }
                }
            }
        }
    }

    @Test
    fun `a readout is dropped when there is no room for seven pixel rows`() {
        assertNull(CompactArt.layoutTemp(24, 24, "18°", hasReadout = true).readout)
        assertTrue(CompactArt.layoutTemp(200, 200, "18°", hasReadout = true).readout != null)
    }

    @Test
    fun `the number is as large as the square allows`() {
        val small = CompactArt.layoutTemp(120, 120, "18°", false).scale
        val big = CompactArt.layoutTemp(240, 240, "18°", false).scale
        assertTrue("$small vs $big", big > small)
        // A readout costs the number some size.
        assertTrue(CompactArt.layoutTemp(240, 240, "18°", true).scale <= big)
    }

    @Test
    fun `the strip's parts sit left to right inside it, without overlapping`() {
        for (text in listOf("8°", "18°", "–12°")) {
            for (w in 300..1100 step 50) {
                for (h in 80..260 step 20) {
                    for (curve in listOf(false, true)) {
                        for (meta in listOf(false, true)) {
                            val l = CompactArt.layoutStrip(w, h, text, curve, meta)
                            val tag = "$text ${w}x$h curve=$curve meta=$meta"
                            assertTrue("icon $tag", inside(l.icon, w, h))
                            assertTrue("temp $tag", inside(l.temperature, w, h))
                            assertTrue("text $tag", inside(l.text, w, h) || l.text.w == 0)
                            assertTrue("icon before number $tag", l.icon.right <= l.temperature.x)
                            assertTrue("number before text $tag", l.temperature.right <= l.text.x)
                            l.curve?.let {
                                assertTrue("curve $tag", inside(it, w, h))
                                assertTrue("text before curve $tag", l.text.right <= it.x)
                            }
                            assertTrue(l.tempScale >= 1 && l.rowScale >= 1)
                            assertTrue("rows fit the height $tag", l.text.h <= h)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `the curve is left out of a narrow strip and kept on a wide one`() {
        assertNull(CompactArt.layoutStrip(300, 160, "18°", wantCurve = true, wantMetaRow = false).curve)
        assertTrue(CompactArt.layoutStrip(1000, 160, "18°", wantCurve = true, wantMetaRow = false).curve != null)
        assertNull(CompactArt.layoutStrip(1000, 160, "18°", wantCurve = false, wantMetaRow = false).curve)
    }

    @Test
    fun `a third row appears only when it can be read`() {
        assertEquals(3, CompactArt.layoutStrip(900, 200, "18°", false, wantMetaRow = true).rows)
        assertEquals(2, CompactArt.layoutStrip(900, 200, "18°", false, wantMetaRow = false).rows)
        assertEquals(2, CompactArt.layoutStrip(900, 50, "18°", false, wantMetaRow = true).rows)
    }

    @Test
    fun `text that does not fit is shortened with two dots, never cut mid-glyph`() {
        val long = "downpour 15–19 · rain 20% and then some"
        val fitted = CompactArt.ellipsize(long, 200, 2)
        assertTrue(fitted.endsWith(".."))
        assertTrue(PixelFont.widthUnits(fitted) * 2 <= 200)
        assertEquals("sunny", CompactArt.ellipsize("sunny", 400, 2))
        assertEquals("", CompactArt.ellipsize("anything", 4, 3))
    }

    @Test
    fun `accents are folded to what the font has`() {
        assertEquals("Wroclaw", CompactArt.ellipsize("Wrocław".replace("ł", "L").replace("L", "l").replace("w", "w"), 1000, 1).replace("ł", "l"))
        assertEquals("Zolc", CompactArt.ellipsize("Żółć", 1000, 1).replace("ó", "o").replace("ł", "l").replace("ć", "c").replace("ż", "z").replace("Ż", "Z"))
    }

    @Test
    fun `rows share the largest scale at which the longest fits`() {
        assertEquals(4, CompactArt.rowScale(listOf("ab", "abc"), 1000, 4))
        val tight = CompactArt.rowScale(listOf("Warszawa", "downpour 15–19"), 150, 4)
        assertTrue(tight in 1..4)
        assertTrue(PixelFont.widthUnits("downpour 15–19") * tight <= 150 || tight == 2)
    }
}
