package dev.pi0trdotsys.homebrewweather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelSpinnerTest {
    @Test
    fun `the ring has sixteen cells, all on the edge of the five by five square`() {
        assertEquals(16, PixelSpinner.RING.size)
        assertEquals(16, PixelSpinner.RING.toSet().size)
        assertTrue(PixelSpinner.RING.all { (x, y) -> x == 0 || x == 4 || y == 0 || y == 4 })
    }

    @Test
    fun `each frame lights a head and a fading tail of four cells`() {
        for (f in 0 until PixelSpinner.FRAMES) {
            val a = PixelSpinner.alphas(f)
            assertEquals(4, a.count { it > 0 })
            assertEquals(255, a.max())
        }
    }

    @Test
    fun `eight frames are exactly one lap, so the loop is seamless`() {
        assertTrue(PixelSpinner.alphas(0).contentEquals(PixelSpinner.alphas(PixelSpinner.FRAMES)))
        assertTrue(!PixelSpinner.alphas(0).contentEquals(PixelSpinner.alphas(1)))
        // the head moves two cells a frame
        assertEquals(PixelSpinner.alphas(0).indexOf(255) + 2, PixelSpinner.alphas(1).indexOf(255))
    }
}
