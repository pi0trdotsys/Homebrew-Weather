package dev.pi0trdotsys.homebrewweather.widget

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RadarBackdropTest {

    @Test
    fun `Wroclaw is in tile 70 at zoom 7 and the window is centred on it`() {
        val (x, _) = RadarBackdrop.worldPixel(51.11, 17.04)
        assertEquals(70, (x / 256).toInt())
        val (ox, oy) = RadarBackdrop.windowOrigin(51.11, 17.04)
        val (px, py) = RadarBackdrop.worldPixel(51.11, 17.04)
        assertEquals(128.0, px - ox, 1.0)
        assertEquals(128.0, py - oy, 1.0)
    }

    @Test
    fun `one to four tiles cover the window, and they contain it`() {
        for ((lat, lon) in listOf(51.11 to 17.04, 0.0 to 0.0, 52.23 to 21.01, 40.7 to -74.0, -33.9 to 151.2)) {
            val tiles = RadarBackdrop.tilesFor(lat, lon)
            assertTrue("$lat,$lon: ${tiles.size}", tiles.size in 1..4)
            val (ox, oy) = RadarBackdrop.windowOrigin(lat, lon)
            for ((wx, wy) in listOf(ox to oy, ox + 255 to oy + 255, ox to oy + 255, ox + 255 to oy)) {
                assertTrue(tiles.contains(Math.floorDiv(wx, 256) to Math.floorDiv(wy, 256)))
            }
        }
    }

    @Test
    fun `a pixel is nothing, rain or heavy by its alpha and colour`() {
        assertEquals(0, RadarBackdrop.classify(0x00000000))
        assertEquals("the faint grey clutter", 0, RadarBackdrop.classify(0x14636159))
        assertEquals("a blue echo", 1, RadarBackdrop.classify(0xFF007FB4.toInt()))
        assertEquals("a light blue one", 1, RadarBackdrop.classify(0xFF88DDEE.toInt()))
        assertEquals("yellow is heavy", 2, RadarBackdrop.classify(0xFFFFEE00.toInt()))
    }

    @Test
    fun `cells need a handful of echo pixels, a stray one is nothing`() {
        val blue = 0xFF007FB4.toInt()
        val yellow = 0xFFFFEE00.toInt()
        val cells = RadarBackdrop.cellsOf { x, y ->
            when {
                x == 3 && y == 3 -> blue // a lone pixel in cell (0,0)
                x in 8..15 && y in 0..7 -> blue // cell (1,0) full of rain
                x in 16..23 && y in 0..7 -> yellow // cell (2,0) heavy
                else -> 0
            }
        }
        assertEquals(RadarBackdrop.GRID * RadarBackdrop.GRID, cells.size)
        assertEquals(0, cells[0])
        assertEquals(1, cells[1])
        assertEquals(2, cells[2])
        assertEquals(0, cells[3])
    }

    @Test
    fun `only RainViewer's own host and a plain frame path are accepted`() {
        fun index(host: String, path: String) =
            JSONObject("""{"host":"$host","radar":{"past":[{"path":"/v2/radar/old"},{"path":"$path"}]}}""")
        assertEquals("/v2/radar/abc123", RadarBackdrop.latestFramePath(index("https://tilecache.rainviewer.com", "/v2/radar/abc123")))
        assertNull(RadarBackdrop.latestFramePath(index("https://evil.example", "/v2/radar/abc123")))
        assertNull(RadarBackdrop.latestFramePath(index("https://tilecache.rainviewer.com", "/v2/radar/../../x")))
        assertNull(RadarBackdrop.latestFramePath(JSONObject("{}")))
    }

    @Test
    fun `a stored map survives encoding and a damaged one is rejected`() {
        val cells = IntArray(RadarBackdrop.GRID * RadarBackdrop.GRID) { it % 3 }
        val back = RadarBackdrop.decode(RadarBackdrop.encode(RadarBackdrop.Map(cells, 1234L)))
        assertNotNull(back)
        assertEquals(1234L, back!!.atMillis)
        assertTrue(cells.contentEquals(back.cells))
        assertNull(RadarBackdrop.decode(null))
        assertNull(RadarBackdrop.decode("12|0101"))
        assertNull(RadarBackdrop.decode("x|" + "0".repeat(1024)))
        assertNull(RadarBackdrop.decode("5|" + "9".repeat(1024)))
    }
}
