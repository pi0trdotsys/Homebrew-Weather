package dev.pi0trdotsys.homebrewweather.widget

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/** How today compares with what is usual for the date, worth a line only when it is far from it. */
data class ClimateNote(
    /** Today's high minus the usual high for the date, degrees C. NaN when unknown. */
    val deltaMaxC: Double = Double.NaN,
    /** The first frost of the season is tonight or today. */
    val firstFrost: Boolean = false,
    /** +1 when today's high beats every high of the date in the archive years, -1 when today's low is below every low, else 0. */
    val record: Int = 0,
)

/**
 * "7° warmer than usual" and "first frost of the season": the two comparisons with the past that earn a place on the widget.
 *
 * ## Normals
 *
 * The usual high and low for each day of the year are the mean of the last [YEARS] full years of Open-Meteo's archive
 * (ERA5), over a window of +-[HALF_WINDOW_DAYS] days around the date so that one odd day does not set the norm. One request
 * per half-degree cell per year, kept in `climate_prefs`; afterwards any day is answered offline.
 *
 * ## First frost
 *
 * It is the first one when a day in this season already had a minimum at or below zero. The season starts on 1 August; the
 * forecast API reaches 92 days back, so the claim is made only from 1 September to 1 December, when that history covers
 * the whole season so far. Outside that window there is simply no claim.
 */
object ClimateNormals {

    const val YEARS = 10
    const val HALF_WINDOW_DAYS = 3

    /** The difference from the usual high at which the widget says so. */
    const val NOTABLE_DELTA_C = 6.0

    /** Usual high and low for each of 366 days (a leap year's calendar, so 29 February has its own). */
    class Normals(
        val tmax: DoubleArray,
        val tmin: DoubleArray,
        /** The warmest high and coldest low of each day (and its neighbours) in the archive years. */
        val recMax: DoubleArray,
        val recMin: DoubleArray,
    )

    private val CUMULATIVE = intArrayOf(0, 31, 60, 91, 121, 152, 182, 213, 244, 274, 305, 335)

    /** 0..365 for a month (1..12) and day, on a leap year's calendar. */
    fun dayIndex(month: Int, day: Int): Int = CUMULATIVE[month - 1] + day - 1

    private fun indexOf(iso: String): Int? {
        if (iso.length < 10) return null
        val m = iso.substring(5, 7).toIntOrNull() ?: return null
        val d = iso.substring(8, 10).toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        return dayIndex(m, d)
    }

    /**
     * The normals from daily [dates] (ISO) with their highs and lows (null for a missing day), or null if there is too little to
     * say anything (fewer than [MIN_SAMPLES] days for some day of the year). Pure.
     */
    fun compute(dates: List<String>, tmax: List<Double?>, tmin: List<Double?>): Normals? {
        val sumMax = DoubleArray(366); val cntMax = IntArray(366)
        val sumMin = DoubleArray(366); val cntMin = IntArray(366)
        for (i in dates.indices) {
            val idx = indexOf(dates[i]) ?: continue
            tmax.getOrNull(i)?.let { sumMax[idx] += it; cntMax[idx]++ }
            tmin.getOrNull(i)?.let { sumMin[idx] += it; cntMin[idx]++ }
        }
        val outMax = DoubleArray(366)
        val outMin = DoubleArray(366)
        val recMax = DoubleArray(366) { Double.NEGATIVE_INFINITY }
        val recMin = DoubleArray(366) { Double.POSITIVE_INFINITY }
        for (i in dates.indices) {
            val idx = indexOf(dates[i]) ?: continue
            for (o in -1..1) {
                val j = Math.floorMod(idx + o, 366)
                tmax.getOrNull(i)?.let { if (it > recMax[j]) recMax[j] = it }
                tmin.getOrNull(i)?.let { if (it < recMin[j]) recMin[j] = it }
            }
        }
        for (i in 0 until 366) {
            var sM = 0.0; var cM = 0; var sN = 0.0; var cN = 0
            for (o in -HALF_WINDOW_DAYS..HALF_WINDOW_DAYS) {
                val j = Math.floorMod(i + o, 366)
                sM += sumMax[j]; cM += cntMax[j]; sN += sumMin[j]; cN += cntMin[j]
            }
            if (cM < MIN_SAMPLES || cN < MIN_SAMPLES) return null
            outMax[i] = sM / cM
            outMin[i] = sN / cN
        }
        return Normals(outMax, outMin, recMax, recMin)
    }

    const val MIN_SAMPLES = 20

    /** Today's high minus the usual one for [isoDate], or NaN. */
    fun deltaMax(normals: Normals, isoDate: String, todayMax: Double): Double {
        val idx = indexOf(isoDate) ?: return Double.NaN
        return if (todayMax.isNaN()) Double.NaN else todayMax - normals.tmax[idx]
    }

    /** +1 for a warmer high than any in the archive for the date, -1 for a colder low than any, else 0. */
    fun record(normals: Normals, isoDate: String, todayMax: Double, todayMin: Double): Int {
        val idx = indexOf(isoDate) ?: return 0
        return when {
            !todayMax.isNaN() && todayMax > normals.recMax[idx] -> 1
            !todayMin.isNaN() && todayMin < normals.recMin[idx] -> -1
            else -> 0
        }
    }

    /**
     * Whether tonight's or today's frost is the first of the season: [todayMin] is at or below zero, no day since
     * 1 August was, and [isoDate] is inside the window the history can vouch for. [pastMins] are the minimums of the days
     * before today, by date.
     */
    fun isFirstFrost(isoDate: String, todayMin: Double, pastMins: Map<String, Double>): Boolean {
        if (todayMin.isNaN() || todayMin > 0.0) return false
        val idx = indexOf(isoDate) ?: return false
        if (idx < dayIndex(9, 1) || idx > dayIndex(12, 1)) return false
        val seasonStart = "${isoDate.substring(0, 4)}-08-01"
        return pastMins.none { (date, min) -> date >= seasonStart && date < isoDate && min <= 0.0 }
    }

    // ------------------------------------------------------------------ the network and the cache

    private const val PREFS = "climate_prefs"

    private fun cell(lat: Double, lon: Double) = "%.1f_%.1f".format(Locale.US, Math.round(lat * 2) / 2.0, Math.round(lon * 2) / 2.0)

    private fun today(offsetSeconds: Int?, nowMs: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(Date(nowMs + (offsetSeconds ?: 0) * 1000L))

    private fun loadNormals(context: Context, key: String, year: Int): Normals? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("n:$key", null) ?: return null
        return try {
            val o = JSONObject(raw)
            if (o.getInt("year") != year) return null
            fun arr(k: String) = o.getJSONArray(k).let { a -> DoubleArray(a.length()) { a.getDouble(it) } }
            // an entry saved before the records were kept has no "rmax": treated as missing, so it is fetched again once
            Normals(arr("max"), arr("min"), arr("rmax"), arr("rmin"))
                .takeIf { it.tmax.size == 366 && it.tmin.size == 366 && it.recMax.size == 366 && it.recMin.size == 366 }
        } catch (e: Exception) {
            null
        }
    }

    private fun fetchNormals(lat: Double, lon: Double, year: Int): Normals? {
        val url = "https://archive-api.open-meteo.com/v1/archive?latitude=$lat&longitude=$lon" +
            "&start_date=${year - YEARS}-01-01&end_date=${year - 1}-12-31&daily=temperature_2m_max,temperature_2m_min&timezone=GMT"
        val daily = WeatherApi.httpGetJson(url).optJSONObject("daily") ?: return null
        val times = daily.optJSONArray("time") ?: return null
        fun col(k: String): List<Double?>? =
            daily.optJSONArray(k)?.let { a -> List(a.length()) { if (a.isNull(it)) null else a.optDouble(it) } }
        val tmax = col("temperature_2m_max") ?: return null
        val tmin = col("temperature_2m_min") ?: return null
        return compute(List(times.length()) { times.getString(it) }, tmax, tmin)
    }

    private fun fetchPastMins(lat: Double, lon: Double): Map<String, Double>? {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&daily=temperature_2m_min&past_days=92&forecast_days=1&timezone=GMT"
        val daily = WeatherApi.httpGetJson(url).optJSONObject("daily") ?: return null
        val times = daily.optJSONArray("time") ?: return null
        val mins = daily.optJSONArray("temperature_2m_min") ?: return null
        return (0 until times.length()).filter { !mins.isNull(it) }.associate { times.getString(it) to mins.getDouble(it) }
    }

    /**
     * The note for [city] given the forecast just fetched: the high against the usual one, and whether it is the first frost.
     * Best-effort — null on any failure — and cheap: normals once a year per cell, the frost history once a day.
     */
    fun noteFor(context: Context, city: WidgetCity, weather: WeatherApi.WeatherData, nowMs: Long = System.currentTimeMillis()): ClimateNote? {
        return try {
            val date = weather.daily.firstOrNull()?.date ?: today(weather.utcOffsetSeconds, nowMs)
            val year = date.substring(0, 4).toInt()
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val key = cell(city.lat, city.lon)
            val normals = loadNormals(context, key, year) ?: fetchNormals(city.lat, city.lon, year)?.also { n ->
                prefs.edit().putString(
                    "n:$key",
                    JSONObject().put("year", year)
                        .put("max", JSONArray().apply { n.tmax.forEach { put(Math.round(it * 10) / 10.0) } })
                        .put("min", JSONArray().apply { n.tmin.forEach { put(Math.round(it * 10) / 10.0) } })
                        .put("rmax", JSONArray().apply { n.recMax.forEach { put(Math.round(it * 10) / 10.0) } })
                        .put("rmin", JSONArray().apply { n.recMin.forEach { put(Math.round(it * 10) / 10.0) } }).toString(),
                ).apply()
            }
            val delta = normals?.let { deltaMax(it, date, weather.daily.firstOrNull()?.tempMax ?: Double.NaN) } ?: Double.NaN

            val record = normals?.let {
                record(it, date, weather.daily.firstOrNull()?.tempMax ?: Double.NaN, weather.daily.firstOrNull()?.tempMin ?: Double.NaN)
            } ?: 0

            var frost = false
            val todayMin = weather.daily.firstOrNull()?.tempMin ?: Double.NaN
            val month = date.substring(5, 7).toInt()
            if (month in 9..12 && !todayMin.isNaN() && todayMin <= 0.0) {
                val cached = prefs.getString("f:$key:$date", null)
                val first = if (cached != null) cached == "1" else {
                    val past = fetchPastMins(city.lat, city.lon)
                    val v = past != null && isFirstFrost(date, todayMin, past)
                    if (past != null) prefs.edit().putString("f:$key:$date", if (v) "1" else "0").apply()
                    v
                }
                frost = first
            }
            if (delta.isNaN() && !frost && record == 0) null else ClimateNote(delta, frost, record)
        } catch (e: Exception) {
            DiagLog.record(context, "climate", e)
            null
        }
    }

    /** Whether [delta] is large enough to say. */
    fun notable(delta: Double): Boolean = !delta.isNaN() && abs(delta) >= NOTABLE_DELTA_C
}
