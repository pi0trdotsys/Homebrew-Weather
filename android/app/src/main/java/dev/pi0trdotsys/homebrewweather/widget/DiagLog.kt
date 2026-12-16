package dev.pi0trdotsys.homebrewweather.widget

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A short log of what went wrong, kept on the device and shown (to copy or share) from settings. Nothing is sent anywhere.
 *
 * The sources are best-effort by design (GIOŚ, the climate archive, RainViewer, IMGW), so a failure shows nowhere: the widget
 * just keeps the last good value. This is where such failures can be read. It holds the last [MAX_LINES] lines, newest last,
 * and records only the source, the kind of error and a message with every address cut down to its host: the addresses carry
 * the place's coordinates, and a log the user is invited to share must not.
 */
object DiagLog {

    const val MAX_LINES = 60
    private const val PREFS = "diag_prefs"
    private const val KEY = "log"
    private const val MAX_MESSAGE = 120

    /** Strips what must not be shared: query strings, paths and ids of addresses, leaving "host". */
    fun scrub(message: String?): String {
        val m = (message ?: "").replace(Regex("""https?://([^/\s?#]+)[^\s]*""")) { it.groupValues[1] }
            .replace(Regex("""\s+"""), " ").trim()
        return if (m.length > MAX_MESSAGE) m.take(MAX_MESSAGE - 1) + "…" else m
    }

    fun line(atMillis: Long, source: String, error: Throwable?, note: String? = null): String {
        val stamp = SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date(atMillis))
        val what = error?.let { it.javaClass.simpleName + (scrub(it.message).takeIf(String::isNotEmpty)?.let { m -> ": $m" } ?: "") }
            ?: scrub(note)
        return "$stamp $source $what".trimEnd()
    }

    /** [existing] (newline-separated) with [newLine] added and only the last [max] lines kept. */
    fun append(existing: String?, newLine: String, max: Int = MAX_LINES): String =
        ((existing ?: "").lines().filter { it.isNotBlank() } + newLine).takeLast(max).joinToString("\n")

    fun record(context: Context, source: String, error: Throwable?, note: String? = null) {
        try {
            val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            synchronized(this) {
                prefs.edit().putString(KEY, append(prefs.getString(KEY, null), line(System.currentTimeMillis(), source, error, note))).apply()
            }
        } catch (_: Exception) {
            // a log must never be the thing that fails
        }
    }

    fun read(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: ""

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }
}
