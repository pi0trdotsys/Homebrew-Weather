package dev.pi0trdotsys.homebrewweather.update

import org.json.JSONArray
import org.json.JSONObject

/** One published release of the app that carries an APK. */
data class Release(
    val version: AppVersion,
    val tag: String,
    val name: String,
    val notes: String,
    val prerelease: Boolean,
    val apkUrl: String,
    val apkName: String,
    val apkSize: Long,
    /** Lower-case hex SHA-256 of the APK when GitHub reports one (`digest: "sha256:…"`), else null. */
    val sha256: String?,
    val pageUrl: String,
)

/**
 * Reads GitHub's "list releases" answer and picks the one worth offering.
 *
 * The APK link is only trusted if it points into this project's own release downloads: a feed
 * (or a man in the middle, or a typo) must not be able to send the app to fetch an installer from
 * anywhere else. Android would refuse an APK signed with a different key anyway, but a download
 * from a stranger is not something to start in the first place.
 */
object ReleaseFeed {

    const val REPO = "pi0trdotsys/Homebrew-Weather"

    /** The only place an update's APK may come from. */
    const val DOWNLOAD_PREFIX = "https://github.com/$REPO/releases/download/"

    fun parse(json: String): List<Release> {
        val array = try {
            JSONArray(json)
        } catch (e: Exception) {
            return emptyList()
        }
        return (0 until array.length()).mapNotNull { runCatching { release(array.getJSONObject(it)) }.getOrNull() }
    }

    private fun release(o: JSONObject): Release? {
        if (o.optBoolean("draft", false)) return null
        val tag = o.optString("tag_name")
        val version = AppVersion.parse(tag) ?: return null
        val assets = o.optJSONArray("assets") ?: return null
        val apk = (0 until assets.length())
            .map { assets.getJSONObject(it) }
            .firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) && trusted(it.optString("browser_download_url")) }
            ?: return null
        val digest = apk.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase()
            ?.takeIf { it.matches(Regex("[0-9a-f]{64}")) }
        return Release(
            version = version,
            tag = tag,
            name = o.optString("name").ifBlank { tag },
            notes = o.optString("body"),
            prerelease = o.optBoolean("prerelease", false) || version.isPrerelease,
            apkUrl = apk.getString("browser_download_url"),
            apkName = apk.getString("name"),
            apkSize = apk.optLong("size", -1L),
            sha256 = digest,
            pageUrl = o.optString("html_url"),
        )
    }

    /**
     * A release's notes as plain text for the update screen: the "Installing" section (it is for people
     * reading GitHub) and the markdown marks removed, bullets as "•", cut at a word at most [maxChars] long.
     */
    fun plainNotes(body: String, maxChars: Int = 320): String {
        val lines = withoutInstalling(body).lines()
            .map { line ->
                line.trim()
                    .trimStart('#')
                    .replace(COMMIT, "")
                    .replace(Regex("""\[([^\]]*)]\([^)]*\)"""), "$1")
                    .replace("**", "").replace("__", "").replace("`", "")
                    .replace(Regex("""^[-*]\s+"""), "• ")
                    .replace(Regex("""(?<!\S)\*(\S[^*]*)\*"""), "$1")
                    .trim()
            }
            .filter { it.isNotEmpty() }
        val text = lines.joinToString("\n")
        if (text.length <= maxChars) return text
        return text.take(maxChars).substringBeforeLast(' ', text.take(maxChars)).trimEnd(',', ';', ':', '-', ' ') + "…"
    }

    private fun withoutInstalling(body: String): String =
        body.substring(0, Regex("""(?im)^#{1,6}\s*install""").find(body)?.range?.first ?: body.length)

    /** The commit links Release Please puts after each change. */
    private val COMMIT = Regex("""\s*\(\[[0-9a-f]{7,40}]\([^)]*\)\)""")

    /**
     * What changed, one short line each, for the notification. A paragraph or a point that opens with a bold
     * "**Fog.**" is named by it; any other point is taken whole. The "Also" section (how the release was checked) and
     * "Installing" are left out.
     */
    fun changeLines(body: String): List<String> {
        var skip = false
        return withoutInstalling(body).lines().mapNotNull { raw ->
            val line = raw.trim()
            if (line.startsWith("#")) {
                skip = line.trimStart('#').trim().equals("also", ignoreCase = true)
                return@mapNotNull null
            }
            if (skip || line.isEmpty()) return@mapNotNull null
            val lead = Regex("""^(?:[-*]\s+)?\*\*(.+?)\*\*""").find(line)?.groupValues?.get(1)?.trim()?.trimEnd('.', ':')
            when {
                !lead.isNullOrEmpty() -> plainNotes(lead, Int.MAX_VALUE)
                Regex("""^[-*]\s+""").containsMatchIn(line) -> plainNotes(line, Int.MAX_VALUE).removePrefix("• ")
                else -> null
            }?.takeIf { it.isNotEmpty() }
        }.distinct()
    }

    /** Whether [url] is a download link of this project's releases. */
    fun trusted(url: String): Boolean = url.startsWith(DOWNLOAD_PREFIX) && !url.contains("..") && !url.contains('@')

    /**
     * The newest release above [installed], or null if the app is up to date. Pre-releases count only
     * when the installed version is one itself: someone on a stable build is not offered a beta, someone
     * on a beta is offered the next beta and the stable that follows it.
     */
    fun newer(releases: List<Release>, installed: AppVersion): Release? = since(releases, installed).firstOrNull()

    /** Every release above [installed] by the same rule, newest first: an update brings the changes of all of them. */
    fun since(releases: List<Release>, installed: AppVersion): List<Release> =
        releases
            .filter { installed.isPrerelease || !it.prerelease }
            .filter { it.version > installed }
            .sortedByDescending { it.version }
}

/** What one version changed: its release notes as written on GitHub. */
data class VersionNotes(val version: AppVersion, val body: String)

/** The notes of every version an update brings, kept between runs. */
internal object NotesStore {
    private const val MAX_BODY = 8_000

    fun toJson(notes: List<VersionNotes>): String =
        JSONArray(notes.map { JSONObject().put("version", it.version.toString()).put("body", it.body.take(MAX_BODY)) }).toString()

    fun fromJson(raw: String?): List<VersionNotes> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val o = array.getJSONObject(i)
                AppVersion.parse(o.optString("version"))?.let { VersionNotes(it, o.optString("body")) }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}

/** A [Release] kept between runs (only what the update screen needs; the notes are cut short). */
internal object ReleaseStore {
    fun toJson(r: Release): String = JSONObject().apply {
        put("tag", r.tag); put("name", r.name); put("notes", r.notes.take(800)); put("prerelease", r.prerelease)
        put("apkUrl", r.apkUrl); put("apkName", r.apkName); put("apkSize", r.apkSize)
        put("sha256", r.sha256 ?: JSONObject.NULL); put("pageUrl", r.pageUrl)
    }.toString()

    fun fromJson(raw: String?): Release? {
        if (raw.isNullOrBlank()) return null
        return try {
            val o = JSONObject(raw)
            val version = AppVersion.parse(o.getString("tag")) ?: return null
            val url = o.getString("apkUrl")
            if (!ReleaseFeed.trusted(url)) return null
            Release(
                version, o.getString("tag"), o.optString("name"), o.optString("notes"), o.optBoolean("prerelease"),
                url, o.getString("apkName"), o.optLong("apkSize", -1L),
                if (o.isNull("sha256")) null else o.optString("sha256"), o.optString("pageUrl"),
            )
        } catch (e: Exception) {
            null
        }
    }
}
