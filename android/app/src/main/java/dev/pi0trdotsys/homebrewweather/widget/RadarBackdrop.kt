package dev.pi0trdotsys.homebrewweather.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.tan

/**
 * The "radar" background: where it is raining around the widget's place right now, as a faint pixel map behind the numbers.
 *
 * One RainViewer frame (the latest of the last two hours), a 256 × 256 pixel window of it centred on the place at zoom 7
 * (about 190 km across), cut into [GRID] × [GRID] cells. A cell is "rain" or "heavy"; the rest is empty. Only the cells are
 * kept (a thousand digits), not the tiles. Only when a widget has this background: RainViewer then sees roughly where the
 * place is, a few times an hour, and nothing else.
 *
 * Like [Terrain], the network work never happens on the render path: [cached] answers at once, [request] fetches behind it
 * and calls back so the widget redraws.
 */
object RadarBackdrop {

    const val GRID = 32
    const val ZOOM = 7
    private const val TILE = 256
    private const val CELL = TILE / GRID

    /** A map older than this is fetched again (the widget refreshes about twice an hour). */
    const val MAX_AGE_MS = 25 * 60_000L

    /** Older than this it is no longer worth drawing at all. */
    const val USABLE_MS = 3 * 60 * 60_000L
    private const val FAILURE_BACKOFF_MS = 10 * 60_000L
    private const val PREFS_NAME = "radar_prefs"
    private const val HOST = "https://tilecache.rainviewer.com"
    private const val INDEX_URL = "https://api.rainviewer.com/public/weather-maps.json"

    /** [cells] is [GRID] × [GRID] row-major, each 0 (dry), 1 (rain) or 2 (heavy). */
    class Map(val cells: IntArray, val atMillis: Long)

    // ---- pure: tiles, pixels, cells ------------------------------------------------------

    /** World pixel (x, y) of a place at [ZOOM], web-mercator, 256-px tiles. */
    fun worldPixel(lat: Double, lon: Double): Pair<Double, Double> {
        val scale = TILE * (1 shl ZOOM).toDouble()
        val x = (lon + 180.0) / 360.0 * scale
        val s = tan(PI / 4 + Math.toRadians(lat.coerceIn(-85.0, 85.0)) / 2)
        val y = (1 - ln(s) / PI) / 2 * scale
        return x to y
    }

    /** The 256-px window centred on the place: its top-left in world pixels. */
    fun windowOrigin(lat: Double, lon: Double): Pair<Int, Int> {
        val (x, y) = worldPixel(lat, lon)
        return (floor(x).toInt() - TILE / 2) to (floor(y).toInt() - TILE / 2)
    }

    /** The one to four tiles (x, y) that cover the window. */
    fun tilesFor(lat: Double, lon: Double): List<Pair<Int, Int>> {
        val (ox, oy) = windowOrigin(lat, lon)
        val xs = setOf(Math.floorDiv(ox, TILE), Math.floorDiv(ox + TILE - 1, TILE))
        val ys = setOf(Math.floorDiv(oy, TILE), Math.floorDiv(oy + TILE - 1, TILE))
        return ys.flatMap { y -> xs.map { x -> x to y } }
    }

    /**
     * What an echo pixel (ARGB, RainViewer's "universal blue" scheme) means: 0 nothing (transparent, or the faint grey the
     * service paints for clutter), 2 heavy (the yellow to red end of the scale), 1 rain (any blue).
     */
    fun classify(argb: Int): Int {
        val a = argb ushr 24
        if (a < 128) return 0
        val r = (argb shr 16) and 0xFF
        return if (r >= 200) 2 else 1
    }

    /**
     * Cuts the window into cells. [pixelAt] gives the ARGB of window pixel (x, y), 0..255. A cell is rain when at least
     * [MIN_PIXELS] of its 64 pixels are, heavy when that many are heavy; a stray pixel is nothing.
     */
    fun cellsOf(pixelAt: (Int, Int) -> Int): IntArray {
        val out = IntArray(GRID * GRID)
        for (cy in 0 until GRID) for (cx in 0 until GRID) {
            var rain = 0
            var heavy = 0
            for (dy in 0 until CELL) for (dx in 0 until CELL) {
                when (classify(pixelAt(cx * CELL + dx, cy * CELL + dy))) {
                    2 -> { rain++; heavy++ }
                    1 -> rain++
                }
            }
            out[cy * GRID + cx] = if (heavy >= MIN_PIXELS) 2 else if (rain >= MIN_PIXELS) 1 else 0
        }
        return out
    }

    private const val MIN_PIXELS = 8

    /** The newest past frame's path from RainViewer's index, or null if the answer is not what we expect (host and path are fixed). */
    fun latestFramePath(index: org.json.JSONObject): String? {
        if (index.optString("host") != HOST) return null
        val past = index.optJSONObject("radar")?.optJSONArray("past") ?: return null
        val path = past.optJSONObject(past.length() - 1)?.optString("path") ?: return null
        return path.takeIf { Regex("^/v2/radar/[A-Za-z0-9]+$").matches(it) }
    }

    fun encode(map: Map): String = map.atMillis.toString() + "|" + map.cells.joinToString("")

    fun decode(s: String?): Map? {
        if (s == null) return null
        val parts = s.split("|")
        if (parts.size != 2 || parts[1].length != GRID * GRID) return null
        val at = parts[0].toLongOrNull() ?: return null
        val cells = IntArray(GRID * GRID) { parts[1][it] - '0' }
        if (cells.any { it !in 0..2 }) return null
        return Map(cells, at)
    }

    // ---- storage and fetching (never on the render path) ------------------------------------

    private val executor = Executors.newSingleThreadExecutor()
    private val inFlight = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    private fun key(lat: Double, lon: Double) = String.format(java.util.Locale.US, "%.1f_%.1f", lat, lon)

    /** The stored map for the place, if there is one and it is still worth drawing. */
    fun cached(context: Context, lat: Double, lon: Double, now: Long = System.currentTimeMillis()): Map? {
        val m = decode(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString("m_${key(lat, lon)}", null))
        return m?.takeIf { now - it.atMillis in 0..USABLE_MS }
    }

    /** The frame paths of the index, oldest first, each checked the way [latestFramePath] checks the newest. */
    fun framePaths(index: org.json.JSONObject): List<String> {
        if (index.optString("host") != HOST) return emptyList()
        val past = index.optJSONObject("radar")?.optJSONArray("past") ?: return emptyList()
        return (0 until past.length()).mapNotNull { past.optJSONObject(it)?.optString("path") }
            .filter { Regex("^/v2/radar/[A-Za-z0-9]+$").matches(it) }
    }

    /** How many frames back the older of the two frames is: with 10-minute frames, this is [RadarNowcast.FRAME_GAP_MIN] minutes. */
    private const val PREVIOUS_BACK = 2

    private fun cellsAt(path: String, lat: Double, lon: Double): IntArray {
        val (ox, oy) = windowOrigin(lat, lon)
        val tiles = tilesFor(lat, lon).associateWith { (tx, ty) -> decodeTile("$HOST$path/$TILE/$ZOOM/$tx/$ty/2/1_1.png") }
        return cellsOf { x, y ->
            val wx = ox + x
            val wy = oy + y
            tiles[Math.floorDiv(wx, TILE) to Math.floorDiv(wy, TILE)]?.get(Math.floorMod(wy, TILE) * TILE + Math.floorMod(wx, TILE)) ?: 0
        }
    }

    /** Fetches the newest frame (and, best-effort, the one [PREVIOUS_BACK] before it) and stores both. Throws on failure. */
    private fun fetchAndStore(context: Context, lat: Double, lon: Double, withPrevious: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val k = key(lat, lon)
        val paths = framePaths(WeatherApi.httpGetJson(INDEX_URL))
        val newest = paths.lastOrNull() ?: throw RuntimeException("no frame")
        val now = System.currentTimeMillis()
        val cells = cellsAt(newest, lat, lon)
        val edit = prefs.edit().putString("m_$k", encode(Map(cells, now))).remove("failed_$k")
        if (withPrevious) {
            val older = paths.getOrNull(paths.size - 1 - PREVIOUS_BACK)
            val prev = try { older?.let { cellsAt(it, lat, lon) } } catch (e: Exception) { null }
            if (prev != null) edit.putString("p_$k", encode(Map(prev, now - RadarNowcast.FRAME_GAP_MIN * 60_000L))) else edit.remove("p_$k")
        }
        edit.apply()
    }

    /** The newest stored map and, if the nowcast fetched it, the one 20 minutes before; null when there is no usable newest one. */
    fun cachedPair(context: Context, lat: Double, lon: Double, now: Long = System.currentTimeMillis()): Pair<Map, Map?>? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cur = decode(prefs.getString("m_${key(lat, lon)}", null))?.takeIf { now - it.atMillis in 0..USABLE_MS } ?: return null
        return cur to decode(prefs.getString("p_${key(lat, lon)}", null))
    }

    /** Fetches a fresh map behind the scenes if the stored one is old, then calls [onDone] on that thread so the widget redraws. */
    fun request(context: Context, lat: Double, lon: Double, now: Long = System.currentTimeMillis(), onDone: () -> Unit) {
        val k = key(lat, lon)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val have = decode(prefs.getString("m_$k", null))
        if (have != null && now - have.atMillis in 0 until MAX_AGE_MS) return
        if (now - prefs.getLong("failed_$k", 0L) < FAILURE_BACKOFF_MS) return
        if (!inFlight.add(k)) return
        executor.execute {
            try {
                fetchAndStore(context, lat, lon, withPrevious = false)
                onDone()
            } catch (e: Exception) {
                DiagLog.record(context, "radar", e)
                prefs.edit().putLong("failed_$k", System.currentTimeMillis()).apply()
            } finally {
                inFlight.remove(k)
            }
        }
    }

    /**
     * For the rain alert, which is already on a background thread: the same fetch, here and now, with the earlier frame too,
     * unless the stored pair is younger than [NOWCAST_MAX_AGE_MS] or a recent attempt failed. Never throws.
     */
    fun refreshBlocking(context: Context, lat: Double, lon: Double, now: Long = System.currentTimeMillis()) {
        val k = key(lat, lon)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val have = decode(prefs.getString("m_$k", null))
        if (have != null && now - have.atMillis in 0 until NOWCAST_MAX_AGE_MS && prefs.contains("p_$k")) return
        if (now - prefs.getLong("failed_$k", 0L) < FAILURE_BACKOFF_MS) return
        if (!inFlight.add(k)) return
        try {
            fetchAndStore(context, lat, lon, withPrevious = true)
        } catch (e: Exception) {
            DiagLog.record(context, "radar", e)
            prefs.edit().putLong("failed_$k", System.currentTimeMillis()).apply()
        } finally {
            inFlight.remove(k)
        }
    }

    /** The alert's pair is fetched again after this long (RainViewer adds a frame every ten minutes). */
    private const val NOWCAST_MAX_AGE_MS = 9 * 60_000L

    private fun decodeTile(url: String): IntArray {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8_000
            conn.readTimeout = 8_000
            if (conn.responseCode !in 200..299) throw RuntimeException("HTTP ${conn.responseCode}")
            val bmp = BitmapFactory.decodeStream(conn.inputStream) ?: throw RuntimeException("not an image")
            if (bmp.width != TILE || bmp.height != TILE) throw RuntimeException("unexpected size")
            return IntArray(TILE * TILE).also { bmp.getPixels(it, 0, TILE, 0, 0, TILE, TILE) }
        } finally {
            conn.disconnect()
        }
    }

    // ---- drawing -------------------------------------------------------------------

    /** Half the widget's size, like the other backgrounds: it is scaled up and cropped to fill. */
    private const val SCALE = 0.5f

    /**
     * Draws the cells as blocks, the map centred (the widget's place is its middle) and sized to cover the widget; rain in
     * [rain], heavy rain in [heavy], both faint enough that the numbers stay the loudest thing. [quiet] is the
     * high-contrast mode, which wants less going on behind the text.
     */
    fun render(widthPx: Int, heightPx: Int, map: Map, rain: Int, heavy: Int, quiet: Boolean): Bitmap {
        val w = max(16, (widthPx * SCALE).roundToInt())
        val h = max(16, (heightPx * SCALE).roundToInt())
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cell = max(w, h).toFloat() / GRID
        val x0 = (w - cell * GRID) / 2
        val y0 = (h - cell * GRID) / 2
        val damp = if (quiet) 0.5f else 1f
        val paint = Paint().apply { isAntiAlias = false }
        for (cy in 0 until GRID) for (cx in 0 until GRID) {
            val v = map.cells[cy * GRID + cx]
            if (v == 0) continue
            paint.color = ((if (v == 2) ALPHA_HEAVY else ALPHA_RAIN) * damp).roundToInt() shl 24 or ((if (v == 2) heavy else rain) and 0x00FFFFFF)
            canvas.drawRect(x0 + cx * cell, y0 + cy * cell, x0 + (cx + 1) * cell + 0.5f, y0 + (cy + 1) * cell + 0.5f, paint)
        }
        return bmp
    }

    private const val ALPHA_RAIN = 70
    private const val ALPHA_HEAVY = 110
}
