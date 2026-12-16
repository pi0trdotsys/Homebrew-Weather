package dev.pi0trdotsys.homebrewweather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickTileTest {
    @Test
    fun `the tile shows the rounded temperature and the day's range`() {
        val f = QuickTile.face(OutdoorTemperatureExport.Row(5.6, 8.2, 1.9, 0L))
        assertEquals("6°", f.label)
        assertEquals("▲8° ▼2°", f.subtitle)
    }

    @Test
    fun `without a forecast it shows dashes and no subtitle`() {
        val f = QuickTile.face(null)
        assertEquals("––°", f.label)
        assertNull(f.subtitle)
        assertNull(QuickTile.face(OutdoorTemperatureExport.Row(3.0, null, null, 0L)).subtitle)
    }
}
