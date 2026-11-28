package dev.pi0trdotsys.homebrewweather.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseFeedTest {

    private val base = "https://github.com/pi0trdotsys/Homebrew-Weather/releases/download"
    private val sha = "a".repeat(64)

    private fun release(tag: String, pre: Boolean = true, draft: Boolean = false, url: String? = null, digest: String? = "sha256:$sha", name: String = "homebrew-weather-$tag.apk") = """
        {"tag_name":"$tag","name":"Homebrew Weather $tag","body":"notes for $tag","draft":$draft,"prerelease":$pre,
         "html_url":"https://github.com/pi0trdotsys/Homebrew-Weather/releases/tag/$tag",
         "assets":[{"name":"$name","size":4560803,"browser_download_url":"${url ?: "$base/$tag/$name"}"${digest?.let { ",\"digest\":\"$it\"" } ?: ""}}]}
    """.trimIndent()

    private fun feed(vararg r: String) = "[" + r.joinToString(",") + "]"

    private fun v(s: String) = AppVersion.parse(s)!!

    @Test
    fun `reads a release with its apk and checksum`() {
        val r = ReleaseFeed.parse(feed(release("v0.6.0-beta.20"))).single()
        assertEquals(v("0.6.0-beta.20"), r.version)
        assertEquals("v0.6.0-beta.20", r.tag)
        assertEquals("homebrew-weather-v0.6.0-beta.20.apk", r.apkName)
        assertEquals(4560803L, r.apkSize)
        assertEquals(sha, r.sha256)
        assertTrue(r.prerelease)
        assertTrue(r.notes.contains("notes"))
    }

    @Test
    fun `a missing or malformed digest is simply no checksum`() {
        assertNull(ReleaseFeed.parse(feed(release("v1.0.0", pre = false, digest = null))).single().sha256)
        assertNull(ReleaseFeed.parse(feed(release("v1.0.0", pre = false, digest = "sha256:zzz"))).single().sha256)
        assertNull(ReleaseFeed.parse(feed(release("v1.0.0", pre = false, digest = "md5:$sha"))).single().sha256)
    }

    @Test
    fun `drafts, releases without an apk and odd tags are skipped`() {
        val noApk = """{"tag_name":"v0.6.0-beta.21","prerelease":true,"assets":[{"name":"notes.txt","browser_download_url":"$base/v0.6.0-beta.21/notes.txt"}]}"""
        val oddTag = release("nightly")
        val out = ReleaseFeed.parse(feed(release("v0.6.0-beta.22", draft = true), noApk, oddTag, release("v0.6.0-beta.20")))
        assertEquals(listOf("v0.6.0-beta.20"), out.map { it.tag })
    }

    @Test
    fun `garbage in, nothing out`() {
        assertTrue(ReleaseFeed.parse("").isEmpty())
        assertTrue(ReleaseFeed.parse("not json").isEmpty())
        assertTrue(ReleaseFeed.parse("""{"message":"API rate limit exceeded"}""").isEmpty())
        assertTrue(ReleaseFeed.parse("[1,2,3]").isEmpty())
    }

    @Test
    fun `only downloads from this project's releases are trusted`() {
        assertTrue(ReleaseFeed.trusted("$base/v1.0.0/app.apk"))
        assertFalse(ReleaseFeed.trusted("https://evil.example/pi0trdotsys/Homebrew-Weather/releases/download/v1/app.apk"))
        assertFalse(ReleaseFeed.trusted("http://github.com/pi0trdotsys/Homebrew-Weather/releases/download/v1/app.apk"))
        assertFalse(ReleaseFeed.trusted("https://github.com/someone/else/releases/download/v1/app.apk"))
        assertFalse(ReleaseFeed.trusted("$base/../../../../evil/app.apk"))
        assertFalse(ReleaseFeed.trusted("https://github.com/pi0trdotsys/Homebrew-Weather/releases/download@evil.example/app.apk"))
    }

    @Test
    fun `a release whose apk lives elsewhere is dropped`() {
        val elsewhere = release("v0.6.0-beta.21", url = "https://evil.example/app.apk")
        assertTrue(ReleaseFeed.parse(feed(elsewhere)).isEmpty())
    }

    @Test
    fun `someone on a beta is offered the newest newer beta`() {
        val releases = ReleaseFeed.parse(feed(release("v0.6.0-beta.20"), release("v0.6.0-beta.22"), release("v0.6.0-beta.21"), release("v0.6.0-beta.19")))
        assertEquals("v0.6.0-beta.22", ReleaseFeed.newer(releases, v("0.6.0-beta.20"))?.tag)
    }

    @Test
    fun `up to date means nothing is offered`() {
        val releases = ReleaseFeed.parse(feed(release("v0.6.0-beta.20"), release("v0.6.0-beta.19")))
        assertNull(ReleaseFeed.newer(releases, v("0.6.0-beta.20")))
        assertNull(ReleaseFeed.newer(releases, v("0.6.0-beta.21")))
    }

    @Test
    fun `someone on a stable build is not offered a beta`() {
        val releases = ReleaseFeed.parse(feed(release("v0.7.0-beta.1"), release("v0.6.1", pre = false)))
        assertEquals("v0.6.1", ReleaseFeed.newer(releases, v("0.6.0"))?.tag)
        assertNull(ReleaseFeed.newer(ReleaseFeed.parse(feed(release("v0.7.0-beta.1"))), v("0.6.0")))
    }

    @Test
    fun `someone on a beta is offered the stable that follows it`() {
        val releases = ReleaseFeed.parse(feed(release("v0.6.0", pre = false), release("v0.6.0-beta.20")))
        assertEquals("v0.6.0", ReleaseFeed.newer(releases, v("0.6.0-beta.20"))?.tag)
    }

    @Test
    fun `a stored release round trips and an untrusted stored link is refused`() {
        val r = ReleaseFeed.parse(feed(release("v0.6.0-beta.21"))).single()
        assertEquals(r.copy(notes = r.notes.take(800)), ReleaseStore.fromJson(ReleaseStore.toJson(r)))
        assertNull(ReleaseStore.fromJson(ReleaseStore.toJson(r).replace(base, "https://evil.example")))
        assertNull(ReleaseStore.fromJson(null))
        assertNull(ReleaseStore.fromJson("{"))
        assertNotNull(ReleaseStore.fromJson(ReleaseStore.toJson(r)))
    }

    @Test
    fun `release notes become plain text without the install section`() {
        val body = "## A fix for the live background\n\n- **The live background no longer mixes up skies.** Once a widget had [one](https://x.y) weather, `it` kept flipping.\n- A refreshed README.\n\n### Installing\nInstalls over beta.19. Signature: SHA-256 `abc`."
        val plain = ReleaseFeed.plainNotes(body)
        assertEquals("A fix for the live background\n• The live background no longer mixes up skies. Once a widget had one weather, it kept flipping.\n• A refreshed README.", plain)
        assertFalse(plain.contains("Signature"))
    }

    @Test
    fun `long notes are cut at a word`() {
        val long = "word ".repeat(200)
        val plain = ReleaseFeed.plainNotes(long, maxChars = 50)
        assertTrue(plain.length <= 51)
        assertTrue(plain.endsWith("…"))
        assertFalse(plain.endsWith("wor…"))
    }

    @Test
    fun `no notes, no text`() {
        assertEquals("", ReleaseFeed.plainNotes(""))
        assertEquals("", ReleaseFeed.plainNotes("### Installing\nonly this"))
    }
}
