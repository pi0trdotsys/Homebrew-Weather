package dev.pi0trdotsys.homebrewweather.widget

import android.content.Context
import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.sqrt

/** The air as the nearest state monitoring station reports it, not as a model guesses. */
data class SmogReading(
    /** GIOŚ's index, 0 (very good) to 5 (very bad). */
    val level: Int,
    /** The station's town, for "Wrocław: bad". */
    val place: String = "",
    /** Sub-indices for the two dust fractions, -1 when the station does not measure them. */
    val pm25Level: Int = -1,
    val pm10Level: Int = -1,
)

/**
 * Real air quality from GIOŚ (the Chief Inspectorate of Environmental Protection), for places in Poland.
 *
 * The widget's AQI used to be Open-Meteo's model; in the heating season the difference from the station down the road is
 * the whole story. This asks the nearest station that has a current index — one request for the list of all stations
 * (about 290, cached for [STATIONS_TTL_DAYS] days), one for the index of up to [TRY_NEAREST] of the nearest.
 *
 * ## The API (v1, since 2025; the old `/rest/...` paths were withdrawn)
 *
 * - `GET /pjp-api/v1/rest/station/findAll?size=500` — `"Lista stacji pomiarowych"`: an array with `"Identyfikator stacji"`,
 *   `"WGS84 φ N"` and `"WGS84 λ E"` (strings), `"Nazwa miasta"`. One page holds them all.
 * - `GET /pjp-api/v1/rest/aqindex/getIndex/{id}` — `"AqIndex"`: `"Wartość indeksu"` (0-5, null when the station has none now),
 *   `"Wartość indeksu dla wskaźnika PM10"` and `...PM2.5`.
 *
 * No key is needed; the index endpoint allows 1500 requests a minute, the station list 2 — hence the cache.
 */
object Smog {

    const val MAX_KM = 30.0
    const val TRY_NEAREST = 3
    const val STATIONS_TTL_DAYS = 30

    /** The level at which the widget says anything: "satisfactory" and worse. */
    const val NOTABLE_LEVEL = 3

    /** The level (bad) from which the station's reading is worth a notification of its own. */
    const val ALERT_LEVEL = 4

    /**
     * Whether to send the smog alert now: the station says "bad" or worse, it is the heating season (October to April,
     * when it is smoke, and not a hot day's ozone, that makes air bad), and one has not gone out today. [month] is 1-12.
     */
    fun alertDue(reading: SmogReading?, month: Int, alreadySentToday: Boolean, fromLevel: Int = ALERT_LEVEL): Boolean =
        reading != null && reading.level >= fromLevel.coerceIn(3, 5) && !alreadySentToday && (month >= 10 || month <= 4)

    class Station(val id: Int, val lat: Double, val lon: Double, val city: String)

    private const val BASE = "https://api.gios.gov.pl/pjp-api/v1/rest"

    fun parseStations(json: JSONObject): List<Station> {
        val arr = json.optJSONArray("Lista stacji pomiarowych") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val lat = o.optString("WGS84 φ N").toDoubleOrNull() ?: return@mapNotNull null
            val lon = o.optString("WGS84 λ E").toDoubleOrNull() ?: return@mapNotNull null
            val id = o.optInt("Identyfikator stacji", -1).takeIf { it >= 0 } ?: return@mapNotNull null
            Station(id, lat, lon, o.optString("Nazwa miasta"))
        }
    }

    /** Flat-earth distance in km: fine at the scale of a country's stations. */
    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dy = (lat2 - lat1) * 111.2
        val dx = (lon2 - lon1) * 111.2 * cos(Math.toRadians((lat1 + lat2) / 2))
        return sqrt(dx * dx + dy * dy)
    }

    /** The [k] stations nearest to the point and within [MAX_KM], nearest first. */
    fun nearest(stations: List<Station>, lat: Double, lon: Double, k: Int = TRY_NEAREST): List<Station> =
        stations.map { it to distanceKm(lat, lon, it.lat, it.lon) }
            .filter { it.second <= MAX_KM }.sortedBy { it.second }.take(k).map { it.first }

    /** The reading from a `getIndex` response, or null when the station has no index now. */
    fun parseIndex(json: JSONObject, city: String): SmogReading? {
        val o = json.optJSONObject("AqIndex") ?: return null
        fun level(key: String) = if (o.isNull(key)) -1 else o.optInt(key, -1)
        val overall = level("Wartość indeksu").takeIf { it in 0..5 } ?: return null
        return SmogReading(overall, city, level("Wartość indeksu dla wskaźnika PM2.5"), level("Wartość indeksu dla wskaźnika PM10"))
    }

    private const val PREFS = "smog_prefs"

    private fun loadStations(context: Context, nowMs: Long): List<Station>? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val at = prefs.getLong("stations_at", 0L)
        val raw = prefs.getString("stations", null) ?: return null
        if (nowMs - at > STATIONS_TTL_DAYS * 86_400_000L) return null
        return try {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).map { i ->
                val a = arr.getJSONArray(i)
                Station(a.getInt(0), a.getDouble(1), a.getDouble(2), a.getString(3))
            }.takeIf { it.isNotEmpty() }
        } catch (e: Exception) {
            null
        }
    }

    private fun stations(context: Context, nowMs: Long): List<Station>? {
        loadStations(context, nowMs)?.let { return it }
        val fetched = parseStations(WeatherApi.httpGetJson("$BASE/station/findAll?size=500&page=0")).takeIf { it.isNotEmpty() } ?: return null
        val arr = org.json.JSONArray()
        fetched.forEach { arr.put(org.json.JSONArray().put(it.id).put(it.lat).put(it.lon).put(it.city)) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("stations", arr.toString()).putLong("stations_at", nowMs).apply()
        return fetched
    }

    /** The reading for a place, or null: outside Poland, no station near, or the service down. Best-effort. */
    fun forPlace(context: Context, lat: Double, lon: Double, nowMs: Long = System.currentTimeMillis()): SmogReading? {
        // Poland's bounding box; anywhere else there is nothing to ask.
        if (lat !in 48.9..55.0 || lon !in 14.0..24.3) return null
        return try {
            val near = nearest(stations(context, nowMs) ?: return null, lat, lon)
            near.firstNotNullOfOrNull { st ->
                try {
                    parseIndex(WeatherApi.httpGetJson("$BASE/aqindex/getIndex/${st.id}"), st.city)
                } catch (e: Exception) {
                    DiagLog.record(context, "smog", e, "station ${st.id}")
                    null
                }
            }
        } catch (e: Exception) {
            DiagLog.record(context, "smog", e)
            null
        }
    }
}
