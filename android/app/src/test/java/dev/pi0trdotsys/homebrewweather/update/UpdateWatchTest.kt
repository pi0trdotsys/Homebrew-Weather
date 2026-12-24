package dev.pi0trdotsys.homebrewweather.update

import dev.pi0trdotsys.homebrewweather.update.UpdateWatch.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateWatchTest {

    private val installed = AppVersion.parse("0.6.0-beta.39")!!

    private fun release(tag: String) = Release(
        AppVersion.parse(tag)!!, tag, tag, "", true, "${ReleaseFeed.DOWNLOAD_PREFIX}$tag/app.apk", "app.apk", 1L, null, "",
    )

    private inner class FakePhone(var answer: UpdateChecker.Result) : UpdateWatch.Phone {
        override var inUse = false
        override var allowed = true
        override var said: String? = null
        var shown = mutableListOf<String>()
        var works = true
        var cleared = 0
        override fun check() = answer
        override fun say(release: Release) = works.also { if (it) shown += release.tag }
        override fun clear() { cleared++ }
    }

    private fun available(tag: String = "v0.6.0-beta.40") = UpdateChecker.Result.Available(release(tag), installed)

    @Test
    fun `a new version is said once, and the next one again`() {
        val phone = FakePhone(available())
        assertEquals(Outcome.SAID, UpdateWatch.run(phone))
        assertEquals(Outcome.ALREADY_SAID, UpdateWatch.run(phone))
        phone.answer = available("v0.6.0-beta.41")
        assertEquals(Outcome.SAID, UpdateWatch.run(phone))
        assertEquals(listOf("v0.6.0-beta.40", "v0.6.0-beta.41"), phone.shown)
    }

    @Test
    fun `no answer, no new version and the switch off stay silent`() {
        val phone = FakePhone(UpdateChecker.Result.Failed("offline"))
        assertEquals(Outcome.FAILED, UpdateWatch.run(phone))
        assertEquals("a failed check says nothing about the version already announced", 0, phone.cleared)
        phone.answer = UpdateChecker.Result.Disabled
        assertEquals(Outcome.SWITCHED_OFF, UpdateWatch.run(phone))
        phone.answer = UpdateChecker.Result.Current(installed)
        assertEquals(Outcome.UP_TO_DATE, UpdateWatch.run(phone))
        assertEquals(1, phone.cleared)
        assertTrue(phone.shown.isEmpty())
    }

    @Test
    fun `without permission the version waits instead of being lost`() {
        val phone = FakePhone(available()).apply { allowed = false }
        assertEquals(Outcome.BLOCKED, UpdateWatch.run(phone))
        assertNull(phone.said)
        phone.allowed = true
        phone.works = false
        assertEquals(Outcome.BLOCKED, UpdateWatch.run(phone))
        assertNull(phone.said)
        phone.works = true
        assertEquals(Outcome.SAID, UpdateWatch.run(phone))
    }

    @Test
    fun `with the app on the screen the banner is enough`() {
        val phone = FakePhone(available()).apply { inUse = true }
        assertEquals(Outcome.IN_APP, UpdateWatch.run(phone))
        phone.inUse = false
        assertEquals(Outcome.SAID, UpdateWatch.run(phone))
    }

    @Test
    fun `nights are quiet`() {
        for (hour in listOf(22, 23, 0, 7)) assertTrue("$hour", UpdateWatch.quietHour(hour))
        for (hour in listOf(8, 12, 21)) assertFalse("$hour", UpdateWatch.quietHour(hour))
    }

    @Test
    fun `a long list ends on a whole change and counts the rest`() {
        val more = { n: Int -> "+$n" }
        assertEquals("• one\n• two", UpdateWatch.summary(listOf("one", "two"), 100, more))
        val text = UpdateWatch.summary(List(50) { "change number $it" }, 100, more)
        assertTrue(text, text.length <= 100)
        assertEquals(50, text.lines().dropLast(1).size + text.lines().last().removePrefix("+").toInt())
        assertEquals("+1", UpdateWatch.summary(listOf("x".repeat(200)), 100, more))
    }

    @Test
    fun `an update brings the changes of the versions it skips`() {
        val all = listOf("v0.6.0-beta.38", "v0.6.0-beta.41", "v0.6.0-beta.39", "v0.6.0-beta.40").map(::release)
        assertEquals(listOf("v0.6.0-beta.41", "v0.6.0-beta.40"), ReleaseFeed.since(all, installed).map { it.tag })
    }

    @Test
    fun `changes are named by their bold openings, points are taken whole`() {
        val body = """
            ## Highlights

            **Fog.** A morning warning when two or more foggy hours are forecast.

            Some closing words.

            ## Fixes

            - The "tomorrow" warnings are no longer [skipped](https://x.y).
            - **Radar.** It had two maps.
            * strzałka na radarze ([696d7de](https://github.com/x/y/commit/696d7de))

            ## Also

            - Covered by unit tests.

            ### Installing
            - Installs over beta.38.
        """.trimIndent()
        assertEquals(listOf("Fog", "The \"tomorrow\" warnings are no longer skipped.", "Radar", "strzałka na radarze"), ReleaseFeed.changeLines(body))
        assertTrue(ReleaseFeed.plainNotes(body, Int.MAX_VALUE).contains("• strzałka na radarze\n"))
    }

    @Test
    fun `stored notes round trip, and garbage is no notes`() {
        val notes = listOf(VersionNotes(installed, "- one\n- \"two\""))
        assertEquals(notes, NotesStore.fromJson(NotesStore.toJson(notes)))
        for (bad in listOf(null, "", "{", "[1]")) assertTrue("$bad", NotesStore.fromJson(bad).isEmpty())
    }
}
