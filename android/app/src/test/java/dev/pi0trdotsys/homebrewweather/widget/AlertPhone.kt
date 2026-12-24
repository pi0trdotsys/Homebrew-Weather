package dev.pi0trdotsys.homebrewweather.widget

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Settings and memory kept in a map: enough of a [Context] for the alert rules to run without a device. */
internal class MemoryContext : ContextWrapper(null) {
    private val files = HashMap<String, MemoryPrefs>()
    /** How long a read takes: with a little, two refreshes at once really do overlap. */
    @Volatile var slowMs = 0L
    override fun getApplicationContext(): Context = this
    override fun getSystemService(name: String): Any? = null
    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
        synchronized(files) { files.getOrPut(name) { MemoryPrefs { if (slowMs > 0) Thread.sleep(slowMs) } } }

    /** A setting as the app's own settings screen writes it. */
    fun set(key: String, value: Any) {
        getSharedPreferences("CapacitorStorage", 0).edit().putString(key, value.toString()).apply()
    }
}

internal class MemoryPrefs(private val onRead: () -> Unit) : SharedPreferences {
    private val values = HashMap<String, Any?>()
    private inline fun <reified T> read(key: String, default: T): T = synchronized(values) { values[key] as? T ?: default }.also { onRead() }

    override fun getAll(): MutableMap<String, *> = synchronized(values) { HashMap(values) }
    override fun getString(key: String, defValue: String?): String? = synchronized(values) { values[key] as? String ?: defValue }
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? =
        synchronized(values) { (values[key] as? Set<String>)?.toMutableSet() ?: defValues }
    override fun getInt(key: String, defValue: Int) = read(key, defValue)
    override fun getLong(key: String, defValue: Long) = read(key, defValue)
    override fun getFloat(key: String, defValue: Float) = read(key, defValue)
    override fun getBoolean(key: String, defValue: Boolean) = read(key, defValue)
    override fun contains(key: String) = synchronized(values) { key in values }
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val pending = ArrayList<() -> Unit>()
        private fun later(change: () -> Unit) = apply { pending += change }
        override fun putString(key: String, value: String?) = later { values[key] = value }
        override fun putStringSet(key: String, v: MutableSet<String>?) = later { values[key] = v?.toSet() }
        override fun putInt(key: String, value: Int) = later { values[key] = value }
        override fun putLong(key: String, value: Long) = later { values[key] = value }
        override fun putFloat(key: String, value: Float) = later { values[key] = value }
        override fun putBoolean(key: String, value: Boolean) = later { values[key] = value }
        override fun remove(key: String) = later { values.remove(key) }
        override fun clear() = later { values.clear() }
        override fun commit(): Boolean { apply(); return true }
        override fun apply() = synchronized(values) { pending.forEach { it() }; pending.clear() }
    }
}

/** A phone that remembers: what rang, and what lies in the notification shade right now. */
internal class AlertPhone(@Volatile var time: Long) : AlertSystem {
    val shade = LinkedHashMap<Int, Alert>()
    val rang = ArrayList<Alert>()
    val blocked = HashSet<String>()

    override fun now() = time
    override fun allowed(context: Context) = true
    override fun open(context: Context, channelId: String) = channelId !in blocked
    override fun lookAgain(context: Context, minutes: Long) = Unit

    @Synchronized
    override fun post(context: Context, alert: Alert) {
        if (alert.channelId in blocked) return
        shade[alert.id] = alert
        if (!alert.quiet) rang += alert
    }

    @Synchronized
    override fun cancel(context: Context, id: Int) {
        shade.remove(id)
    }
}

/**
 * Weather as it really happens, told by any forecast fetched along the way: how much falls in a quarter of an hour, and what
 * each hour is like. Times are epoch milliseconds.
 */
internal class Weather(private val zone: TimeZone) {
    var mm: (Long) -> Double = { 0.0 }
    var code: (Long) -> Int = { 3 }
    var gust: (Long) -> Double = { 20.0 }
    var temp: (Long) -> Double = { 12.0 }
    var official: List<WeatherApi.OfficialWarning> = emptyList()

    fun forecast(now: Long): WeatherApi.WeatherData {
        val hour = 3_600_000L
        val quarter = 900_000L
        val offset = zone.getOffset(now) / 1000
        fun local(t: Long) = WeatherApi.localMinuteIso(t, offset)
        fun fallsIn(h: Long) = (0 until 4).sumOf { mm(h + it * quarter) }
        fun codeAt(h: Long) = code(h).let { if (it < 50 && fallsIn(h) >= 0.1) 61 else it }

        val firstHour = now - Math.floorMod(now, hour)
        val hours = (0 until 72).map { firstHour + it * hour }
        val hourly = hours.map { h ->
            WeatherApi.HourlyEntry(
                time = local(h), precipitationProbability = if (fallsIn(h) >= 0.1) 90 else 5, weatherCode = codeAt(h),
                temperature = temp(h), isDay = true, precipitationMm = fallsIn(h), windGustKmh = gust(h),
            )
        }
        val midnight = Calendar.getInstance(zone).apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val daily = (0 until 3).map { d ->
            val day = (0 until 24).map { midnight + d * 24 * hour + it * hour }
            WeatherApi.DailyEntry(
                date = local(day[0]).take(10), weatherCode = day.maxOf(::codeAt), tempMax = day.maxOf(temp), tempMin = day.minOf(temp),
                precipitationProbabilityMax = if (day.any { fallsIn(it) >= 0.1 }) 90 else 5, precipitationSumMm = day.sumOf(::fallsIn),
                uvIndexMax = 1.0, windGustMaxKmh = day.maxOf(gust),
            )
        }
        val firstQuarter = now - Math.floorMod(now, quarter)
        return WeatherApi.WeatherData(
            isDay = true, currentWeatherCode = if (mm(firstQuarter) >= 0.1) codeAt(firstHour) else minOf(codeAt(firstHour), 3), currentTemperature = temp(now),
            daily = daily, hourly = hourly, utcOffsetSeconds = offset, official = official,
            nowcast = (0 until RainNowcast.STEPS_REQUESTED).map { i ->
                (firstQuarter + i * quarter).let { RainNowcast.Step(local(it), mm(it)) }
            },
        )
    }
}

internal fun at(zone: TimeZone, local: String): Long =
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US).apply { timeZone = zone }.parse(local)!!.time
