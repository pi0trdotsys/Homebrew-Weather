package dev.pi0trdotsys.homebrewweather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RadarNowcastTest {
    private val g = RadarBackdrop.GRID

    /** A block of rain, [size] cells square, with its top-left at (x0, y0). */
    private fun blob(x0: Int, y0: Int, size: Int = 3): IntArray {
        val a = IntArray(g * g)
        for (y in y0 until y0 + size) for (x in x0 until x0 + size) if (x in 0 until g && y in 0 until g) a[y * g + x] = 1
        return a
    }

    @Test
    fun `the shift is how far the block moved`() {
        assertEquals(2 to 0, RadarNowcast.shift(blob(4, 15), blob(6, 15)))
        assertEquals(0 to -3, RadarNowcast.shift(blob(14, 20), blob(14, 17)))
        assertEquals(-1 to 2, RadarNowcast.shift(blob(20, 5), blob(19, 7)))
    }

    @Test
    fun `no rain, too little rain or no movement gives no shift`() {
        assertNull(RadarNowcast.shift(IntArray(g * g), IntArray(g * g)))
        assertNull(RadarNowcast.shift(blob(5, 5, 2), blob(7, 5, 2)))
        assertNull(RadarNowcast.shift(blob(10, 10), blob(10, 10)))
    }

    @Test
    fun `rain heading for the place gets a time, rain heading away does not`() {
        // the block's leading edge is 6 cells west of the middle band and it moves 2 cells east per 20 min: about 50-60 min away
        val coming = blob(8, 15)
        val shift = RadarNowcast.shift(blob(6, 15), coming)!!
        assertEquals(2 to 0, shift)
        val eta = RadarNowcast.minutesUntilRain(coming, shift)
        assertNotNull(eta)
        assertTrue("$eta", eta!! in 20..60)
        assertNull(RadarNowcast.minutesUntilRain(blob(5, 15), -2 to 0))
    }

    @Test
    fun `rain already on the place is not an arrival`() {
        val here = blob(15, 15)
        assertTrue(RadarNowcast.rainingAtPlace(here))
        assertNull(RadarNowcast.minutesUntilRain(here, 1 to 0))
        assertFalse(RadarNowcast.rainingAtPlace(blob(2, 2)))
    }

    @Test
    fun `rain too far to arrive within the look-ahead is not announced`() {
        val far = blob(0, 15)
        assertNull(RadarNowcast.minutesUntilRain(far, 1 to 0))
    }
}
