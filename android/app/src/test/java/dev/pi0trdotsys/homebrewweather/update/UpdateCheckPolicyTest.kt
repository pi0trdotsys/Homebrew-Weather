package dev.pi0trdotsys.homebrewweather.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckPolicyTest {

    private val hour = 60L * 60 * 1000
    private val now = 1_800_000_000_000L

    @Test
    fun `the first check is due`() {
        assertTrue(UpdateChecker.due(now, 0L, 0L))
    }

    @Test
    fun `a success is good for twelve hours`() {
        assertFalse(UpdateChecker.due(now, now - 11 * hour, now - 11 * hour))
        assertTrue(UpdateChecker.due(now, now - 12 * hour, now - 12 * hour))
        assertTrue(UpdateChecker.due(now, now - 30 * hour, now - 30 * hour))
    }

    @Test
    fun `after a failure the next try waits an hour, not twelve`() {
        // never succeeded, tried 10 minutes ago
        assertFalse(UpdateChecker.due(now, 0L, now - hour / 6))
        assertTrue(UpdateChecker.due(now, 0L, now - hour))
        // succeeded a day ago, failed 10 minutes ago
        assertFalse(UpdateChecker.due(now, now - 24 * hour, now - hour / 6))
        assertTrue(UpdateChecker.due(now, now - 24 * hour, now - hour))
    }

    @Test
    fun `a clock that went backwards is not a reason to wait`() {
        assertTrue(UpdateChecker.due(now, now + 5 * hour, now + 5 * hour))
    }
}
