package dev.pi0trdotsys.homebrewweather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagLogTest {
    @Test
    fun `addresses are cut down to their host so coordinates never reach the log`() {
        val m = DiagLog.scrub("HTTP 429 for https://api.open-meteo.com/v1/forecast?latitude=51.11&longitude=17.04&hourly=x: too many")
        assertEquals("HTTP 429 for api.open-meteo.com: too many", m)
        assertFalse(m.contains("51.11"))
    }

    @Test
    fun `a long message is shortened`() {
        assertTrue(DiagLog.scrub("x".repeat(500)).length <= 120)
    }

    @Test
    fun `a line names the source and the kind of error`() {
        val l = DiagLog.line(0L, "smog", RuntimeException("HTTP 500 for https://api.gios.gov.pl/a?b=1"))
        assertTrue(l, l.contains(" smog RuntimeException: HTTP 500 for api.gios.gov.pl"))
    }

    @Test
    fun `only the newest lines are kept, in order`() {
        var log: String? = null
        for (i in 1..5) log = DiagLog.append(log, "l$i", max = 3)
        assertEquals("l3\nl4\nl5", log)
    }
}
