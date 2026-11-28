package dev.pi0trdotsys.homebrewweather.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {

    private fun v(s: String) = AppVersion.parse(s)!!

    @Test
    fun `parses the versions this project publishes`() {
        assertEquals(AppVersion(0, 6, 0, listOf("beta", "20")), v("0.6.0-beta.20"))
        assertEquals(AppVersion(0, 6, 0, listOf("beta", "20")), v("v0.6.0-beta.20"))
        assertEquals(AppVersion(1, 0, 0), v("1.0.0"))
        assertEquals(AppVersion(1, 2, 3), v(" v1.2.3 "))
        assertEquals(AppVersion(1, 2, 3), v("1.2.3+build.7"))
    }

    @Test
    fun `refuses what is not a version`() {
        for (bad in listOf(null, "", "latest", "1.0", "v1", "1.0.x", "beta", "1.0.0.0")) assertNull("$bad", AppVersion.parse(bad))
    }

    @Test
    fun `a later beta is newer than an earlier one, numerically`() {
        assertTrue(v("0.6.0-beta.20") > v("0.6.0-beta.19"))
        assertTrue(v("0.6.0-beta.10") > v("0.6.0-beta.9"))
        assertTrue(v("0.6.0-beta.2") > v("0.6.0-beta.1"))
    }

    @Test
    fun `a stable release is newer than its own betas`() {
        assertTrue(v("0.6.0") > v("0.6.0-beta.99"))
        assertTrue(v("0.6.0-rc.1") > v("0.6.0-beta.20"))
    }

    @Test
    fun `numbers outrank pre-release tags`() {
        assertTrue(v("0.7.0-beta.1") > v("0.6.0"))
        assertTrue(v("1.0.0-alpha") > v("0.9.9"))
        assertTrue(v("0.6.1") > v("0.6.0"))
        assertTrue(v("0.10.0") > v("0.9.0"))
    }

    @Test
    fun `identifiers compare as semver says`() {
        assertTrue(v("1.0.0-alpha.1") > v("1.0.0-alpha"))
        assertTrue(v("1.0.0-alpha.beta") > v("1.0.0-alpha.1"))
        assertTrue(v("1.0.0-beta.2") < v("1.0.0-beta.11"))
        assertEquals(0, v("1.0.0-beta.1").compareTo(v("v1.0.0-beta.1")))
    }

    @Test
    fun `prerelease flag and printing`() {
        assertTrue(v("0.6.0-beta.20").isPrerelease)
        assertFalse(v("0.6.0").isPrerelease)
        assertEquals("0.6.0-beta.20", v("v0.6.0-beta.20").toString())
        assertEquals("1.2.3", v("1.2.3").toString())
    }
}
