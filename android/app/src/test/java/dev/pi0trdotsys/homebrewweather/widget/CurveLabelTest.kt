package dev.pi0trdotsys.homebrewweather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CurveLabelTest {
    private val now = floatArrayOf(0f, 10f, 12f, 30f)
    private val sun = floatArrayOf(90f, 20f, 110f, 40f)

    @Test
    fun `a free label stays where it is`() {
        assertEquals(50f, WidgetGraphics.nudgeLabel(50f, 20f, 15f, 10f, listOf(now, sun), 200f), 0.01f)
    }

    @Test
    fun `a label on the now marker steps to its right edge`() {
        assertEquals(12f, WidgetGraphics.nudgeLabel(2f, 20f, 15f, 10f, listOf(now), 200f), 0.01f)
    }

    @Test
    fun `a label on a sun marker moves to whichever side is nearer`() {
        val left = WidgetGraphics.nudgeLabel(85f, 20f, 25f, 10f, listOf(sun), 200f)
        assertEquals(70f, left, 0.01f) // 90 - 20
        val right = WidgetGraphics.nudgeLabel(100f, 20f, 25f, 10f, listOf(sun), 200f)
        assertEquals(110f, right, 0.01f)
    }

    @Test
    fun `it never leaves the bitmap and never lands on an obstacle`() {
        for (x in 0..180 step 7) {
            val r = WidgetGraphics.nudgeLabel(x.toFloat(), 20f, 25f, 10f, listOf(now, sun), 200f)
            assertTrue("$x -> $r", r in 0f..180f)
            assertTrue("$x -> $r", r >= sun[2] || r + 20f <= sun[0] || r >= now[2] || r + 20f <= now[0])
        }
    }
}
