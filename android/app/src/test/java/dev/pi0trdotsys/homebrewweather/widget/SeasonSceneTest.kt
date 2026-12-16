package dev.pi0trdotsys.homebrewweather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeasonSceneTest {
    private fun loop(kind: WidgetScene.Kind, f: Int, season: WidgetScene.Season) =
        WidgetScene.loop(kind, 80, 50, f, WidgetScene.LOOP_FRAMES, 7, season)

    @Test
    fun `winter and autumn are the months you would think`() {
        assertEquals(WidgetScene.Season.WINTER, WidgetScene.seasonOf(1))
        assertEquals(WidgetScene.Season.WINTER, WidgetScene.seasonOf(12))
        assertEquals(WidgetScene.Season.AUTUMN, WidgetScene.seasonOf(10))
        assertEquals(WidgetScene.Season.NONE, WidgetScene.seasonOf(7))
    }

    @Test
    fun `a calm sky gains marks in season and none otherwise`() {
        val plain = loop(WidgetScene.Kind.CLOUD, 0, WidgetScene.Season.NONE).size
        assertTrue(loop(WidgetScene.Kind.CLOUD, 0, WidgetScene.Season.WINTER).size > plain)
        assertTrue(loop(WidgetScene.Kind.CLOUD, 0, WidgetScene.Season.AUTUMN).any { it.tone == 1 })
        assertTrue(loop(WidgetScene.Kind.SUN, 0, WidgetScene.Season.WINTER).any { it.tone == 2 })
    }

    @Test
    fun `rain and storms are left alone`() {
        for (k in listOf(WidgetScene.Kind.RAIN, WidgetScene.Kind.STORM, WidgetScene.Kind.SNOW, WidgetScene.Kind.FOG)) {
            assertEquals(loop(k, 2, WidgetScene.Season.NONE), loop(k, 2, WidgetScene.Season.WINTER))
        }
    }

    @Test
    fun `the seasonal loop is seamless`() {
        val first = loop(WidgetScene.Kind.SUN, 0, WidgetScene.Season.WINTER)
        val wrapped = WidgetScene.loop(WidgetScene.Kind.SUN, 80, 50, WidgetScene.LOOP_FRAMES, WidgetScene.LOOP_FRAMES, 7, WidgetScene.Season.WINTER)
        assertEquals(first, wrapped)
    }
}
