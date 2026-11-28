package dev.pi0trdotsys.homebrewweather.update

/**
 * A semantic version as this app writes them: `0.6.0-beta.20`, optionally with a leading `v` (a git
 * tag) or a build suffix. Ordering follows semver: the numbers first, then a version without a
 * pre-release tag beats the same numbers with one, and pre-release identifiers compare one by one
 * (numbers numerically, below words; a shorter list below a longer one it is a prefix of).
 */
data class AppVersion(val major: Int, val minor: Int, val patch: Int, val pre: List<String> = emptyList()) : Comparable<AppVersion> {

    val isPrerelease: Boolean get() = pre.isNotEmpty()

    override fun compareTo(other: AppVersion): Int {
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch }).let { if (it != 0) return it }
        if (pre.isEmpty() && other.pre.isEmpty()) return 0
        if (pre.isEmpty()) return 1
        if (other.pre.isEmpty()) return -1
        for (i in 0 until minOf(pre.size, other.pre.size)) {
            val c = compareIdentifier(pre[i], other.pre[i])
            if (c != 0) return c
        }
        return pre.size.compareTo(other.pre.size)
    }

    override fun toString(): String = "$major.$minor.$patch" + if (pre.isEmpty()) "" else "-" + pre.joinToString(".")

    private fun compareIdentifier(a: String, b: String): Int {
        val an = a.toIntOrNull()
        val bn = b.toIntOrNull()
        return when {
            an != null && bn != null -> an.compareTo(bn)
            an != null -> -1
            bn != null -> 1
            else -> a.compareTo(b)
        }
    }

    companion object {
        private val PATTERN = Regex("""^v?(\d+)\.(\d+)\.(\d+)(?:-([0-9A-Za-z.\-]+?))?(?:\+[0-9A-Za-z.\-]+)?$""")

        /** The version in [raw] (`v0.6.0-beta.20`, `0.6.0`, ...), or null if it is not one. */
        fun parse(raw: String?): AppVersion? {
            val m = PATTERN.matchEntire(raw?.trim().orEmpty()) ?: return null
            val pre = m.groupValues[4].takeIf { it.isNotEmpty() }?.split('.') ?: emptyList()
            return AppVersion(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt(), pre)
        }
    }
}
