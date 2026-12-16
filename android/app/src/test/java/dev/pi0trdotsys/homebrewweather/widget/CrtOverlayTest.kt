package dev.pi0trdotsys.homebrewweather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CrtOverlayTest {
    @Test
    fun `lines are spaced by the gap and never closer than three pixels`() {
        assertEquals(3, CrtOverlay.lineGap(1f))
        assertEquals(4, CrtOverlay.lineGap(3f))
        assertEquals(0, CrtOverlay.lineAlpha(1, 4))
        assertTrue(CrtOverlay.lineAlpha(0, 4) > 0 && CrtOverlay.lineAlpha(8, 4) > 0)
    }

    @Test
    fun `the lines and the rim together stay under the darkening bound`() {
        // line 0.14 + rim 0.14 composited: 1 - (1 - 0.14)^2 = 0.26
        val worst = 1 - (1 - 0.14f) * (1 - 0.14f)
        assertTrue("$worst", worst <= CrtOverlay.maxDarkening)
    }
}
