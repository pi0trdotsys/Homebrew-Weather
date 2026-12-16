package dev.pi0trdotsys.homebrewweather.widget

import org.junit.Assert.assertTrue
import org.junit.Test

class MoonSceneTest {
    private val day = 86_400_000L
    private val newMoon = 947_182_440_000L // 2000-01-06 18:14 UTC

    private fun lit(ms: Long) = WidgetScene.moon(60, 40, ms).filter { it.alpha > 0x80 }

    @Test
    fun `a new moon is dark, a full one is a whole disc`() {
        val all = WidgetScene.moon(60, 40, newMoon).size
        assertTrue("new moon is almost all dark", lit(newMoon + 1000).size < all / 5)
        assertTrue("full moon is almost all lit", lit(newMoon + (14.77 * day).toLong()).size > all * 9 / 10)
        assertTrue(lit(newMoon + 15 * day).size > lit(newMoon + 4 * day).size)
    }

    @Test
    fun `the crescent grows on the right while waxing and on the left while waning`() {
        val waxing = WidgetScene.moon(60, 40, newMoon + 5 * day)
        val waning = WidgetScene.moon(60, 40, newMoon + 24 * day)
        val cx = waxing.map { it.x }.average()
        assertTrue(waxing.filter { it.alpha > 0x80 }.map { it.x }.average() > cx)
        assertTrue(waning.filter { it.alpha > 0x80 }.map { it.x }.average() < cx)
    }

    @Test
    fun `a scene too small for it draws no moon`() {
        assertTrue(WidgetScene.moon(16, 8, newMoon).isEmpty())
    }
}
