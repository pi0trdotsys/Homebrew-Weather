package dev.pi0trdotsys.homebrewweather.widget

import dev.pi0trdotsys.homebrewweather.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotifIconTest {
    private fun id(k: Int) = 4242 * 100 + k

    @Test
    fun `heat gets the sun and cold the snowflake`() {
        assertEquals(R.drawable.ic_stat_sun, NotifIcon.forAlert("temp_extreme_alerts", id(2)))
        assertEquals(R.drawable.ic_stat_sun, NotifIcon.forAlert("temp_extreme_alerts", id(17)))
        assertEquals(R.drawable.ic_stat_snow, NotifIcon.forAlert("temp_extreme_alerts", id(3)))
        assertEquals(R.drawable.ic_stat_snow, NotifIcon.forAlert("temp_extreme_alerts", id(16)))
    }

    @Test
    fun `each channel has its own phenomenon`() {
        assertEquals(R.drawable.ic_stat_rain, NotifIcon.forAlert("rain_alerts", id(11)))
        assertEquals(R.drawable.ic_stat_wind, NotifIcon.forAlert("gust_alerts", id(18)))
        assertEquals(R.drawable.ic_stat_haze, NotifIcon.forAlert("aqi_alerts", id(12)))
        assertEquals(R.drawable.ic_stat_sun, NotifIcon.forAlert("uv_alerts", id(14)))
        assertEquals(R.drawable.ic_stat_bolt, NotifIcon.forAlert("severe_alerts", id(7)))
        assertEquals(R.drawable.ic_stat_thermo, NotifIcon.forAlert("temp_swing_alerts", id(4)))
    }

    @Test
    fun `briefs keep the app icon`() {
        assertNull(NotifIcon.forAlert("morning_brief", id(6)))
        assertNull(NotifIcon.forAlert("evening_preview", id(8)))
    }
}
