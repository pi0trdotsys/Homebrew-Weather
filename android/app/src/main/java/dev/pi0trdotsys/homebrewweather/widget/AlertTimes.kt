package dev.pi0trdotsys.homebrewweather.widget

import java.util.Calendar

/** The rain that is falling, or the next to come: when, and of what kind. */
data class RainSpell(val from: Long, val to: Long, val kind: RainWindow.Kind) {
    val news: News get() = News(Topic.RAIN, Rank.SOON, from, to, thunder = kind == RainWindow.Kind.THUNDER)
}

/**
 * When the things alerts speak of happen, read off the forecast. An alert's sentence only says "in about 2 hours"; [AlertLog]
 * needs the hours themselves to tell this afternoon's storm from tonight's. Pure; all times are epoch milliseconds.
 */
internal object AlertTimes {

    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE

    /** How long rain seen only on the radar is taken to last, and how long wet roads stay a danger once they freeze. */
    private const val RADAR_RAIN_MS = HOUR
    private const val ICE_MS = 6 * HOUR

    /** [hour] o'clock (24 is midnight) on this phone's clock, [days] from today. */
    fun clock(now: Long, hour: Int, days: Int = 0): Long = Calendar.getInstance().apply {
        timeInMillis = now
        add(Calendar.DAY_OF_YEAR, days)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** The moment a forecast's local time stands for. */
    private fun moment(localIso: String, weather: WeatherApi.WeatherData): Long? =
        LocalIso.minutes(localIso)?.let { it * MINUTE - (weather.utcOffsetSeconds ?: 3600) * 1000L }

    /** The start of the hour [index] hours into the hourly forecast, whose first hour is the one it was fetched in. */
    fun hour(weather: WeatherApi.WeatherData, now: Long, index: Int): Long {
        val first = weather.hourly.firstOrNull()?.takeIf { weather.utcOffsetSeconds != null }?.let { moment(it.time, weather) }
        return (first ?: (now - Math.floorMod(now, HOUR))) + index * HOUR
    }

    // ---- rain ------------------------------------------------------------------------------------

    /** Rain falling now or next, by the quarter hour where the forecast has that and by the hour where it does not. */
    fun rain(weather: WeatherApi.WeatherData, now: Long): RainSpell? {
        val hourly = RainWindow.find(weather.hourly, weather.currentWeatherCode)?.let { w ->
            window(w, weather, now).let { spell(weather, now, it.from, it.to, w.ongoing) }
        }
        val nowcast = RainNowcast.forWeather(weather, now) ?: return hourly
        if (!nowcast.anyRain) return null
        val from = now + (nowcast.startsInMinutes ?: 0) * MINUTE
        val step = RainNowcast.STEP_MIN * MINUTE
        val steps = weather.nowcast.mapNotNull { s -> moment(s.time, weather)?.let { it to s.mm } }.sortedBy { it.first }
            .dropWhile { it.first + step <= from }
        val dry = steps.firstOrNull { it.second < RainNowcast.WET_MM }?.first
        // Still wet where the quarter hours end: from there on the hours know better.
        val end = dry ?: maxOf(steps.lastOrNull()?.let { it.first + step } ?: from, hourly?.takeIf { it.from <= from + HOUR }?.to ?: 0L)
        return spell(weather, now, from, end, nowcast.ongoing)
    }

    private fun spell(weather: WeatherApi.WeatherData, now: Long, from: Long, to: Long, ongoing: Boolean): RainSpell {
        val codes = weather.hourly.indices.filter { hour(weather, now, it) < to && hour(weather, now, it + 1) > from }
            .map { weather.hourly[it].weatherCode } + if (ongoing) listOf(weather.currentWeatherCode) else emptyList()
        return RainSpell(from, maxOf(from, to), RainWindow.severest(codes))
    }

    /** The rain of an hourly [window]. */
    fun window(window: RainWindow.Window, weather: WeatherApi.WeatherData, now: Long): News = News(
        Topic.RAIN, Rank.SOON,
        from = if (window.ongoing) now else maxOf(now, hour(weather, now, window.startsInHours)),
        to = hour(weather, now, window.endsInHours ?: weather.hourly.size),
    )

    fun rainEnds(weather: WeatherApi.WeatherData, now: Long, inHours: Int): News =
        hour(weather, now, inHours).let { News(Topic.RAIN_END, Rank.SOON, it, it) }

    fun trip(alert: CommuteAlert.Alert, now: Long): News {
        val from = clock(now, alert.from)
        return News(Topic.RAIN, Rank.TRIP, from, clock(now, alert.to), key = "trip $from", thunder = alert.kind == CommuteAlert.Kind.STORM)
    }

    fun radar(minutes: Int, storm: Boolean, now: Long): News = (now + minutes * MINUTE).let {
        if (storm) News(Topic.STORM, Rank.RADAR_STORM, it, it + RADAR_RAIN_MS) else News(Topic.RAIN, Rank.SOON, it, it + RADAR_RAIN_MS)
    }

    // ---- warnings --------------------------------------------------------------------------------

    /** What a [warning] read off the forecast is about, from its first such hour to the last in a row. */
    fun warning(warning: SevereWeather.Warning, weather: WeatherApi.WeatherData, now: Long): List<News> {
        fun goesOn(h: WeatherApi.HourlyEntry) = when (warning.kind) {
            SevereWeather.Kind.HAIL, SevereWeather.Kind.STORM -> h.weatherCode in 95..99
            SevereWeather.Kind.WIND -> h.windGustKmh >= SevereWeather.SEVERE_GUST_KMH
            SevereWeather.Kind.HEAT -> h.temperature >= SevereWeather.EXTREME_HEAT_C
        }
        var end = warning.startsInHours + 1
        while (weather.hourly.getOrNull(end)?.let(::goesOn) == true) end++
        val topics = when (warning.kind) {
            SevereWeather.Kind.HAIL -> listOf(Topic.STORM, Topic.HAIL)
            SevereWeather.Kind.STORM -> listOf(Topic.STORM)
            SevereWeather.Kind.WIND -> listOf(Topic.WIND)
            SevereWeather.Kind.HEAT -> listOf(Topic.HEAT)
        }
        val gust = if (warning.kind == SevereWeather.Kind.WIND) warning.peak else null
        return topics.map { News(it, Rank.WARNING, hour(weather, now, warning.startsInHours), hour(weather, now, end), gustKmh = gust) }
    }

    /** The storm going on or the next in sight, with hail or without. */
    fun storm(weather: WeatherApi.WeatherData, now: Long): News? = (0..SevereWeather.LOOKAHEAD_HOURS)
        .firstOrNull { (if (it == 0) weather.currentWeatherCode else weather.hourly.getOrNull(it)?.weatherCode ?: 0) in 95..99 }
        ?.let { warning(SevereWeather.Warning(SevereWeather.Kind.STORM, it), weather, now).single() }

    /** What an official [warning] is about: more than one thing when it warns of storms with hail or strong gusts. */
    fun official(warning: WeatherApi.OfficialWarning, weather: WeatherApi.WeatherData, now: Long): List<News> {
        val from = moment(warning.from, weather) ?: now
        val main = News(
            ImgwWarnings.topicOf(warning.event), Rank.OFFICIAL,
            from, moment(warning.to, weather) ?: (from + ImgwWarnings.LOOKAHEAD_HOURS * HOUR), key = ImgwWarnings.keyOf(warning),
        )
        if (main.topic != Topic.STORM) return listOf(main)
        return listOfNotNull(
            main,
            main.copy(topic = Topic.HAIL).takeIf { ImgwWarnings.speaksOfHail(warning) },
            ImgwWarnings.gustKmh(warning)?.let { main.copy(topic = Topic.WIND, gustKmh = it) },
        )
    }

    // ---- once a day ------------------------------------------------------------------------------

    /** Something said about today as a whole. */
    fun today(topic: Topic, now: Long): News = News(topic, Rank.TODAY, clock(now, 0), clock(now, 24))

    /** The hours of today that are [like] it. */
    fun today(topic: Topic, weather: WeatherApi.WeatherData, now: Long, like: (WeatherApi.HourlyEntry) -> Boolean): News =
        hours(topic, Rank.TODAY, weather, now, days = 0, like)

    /** The hours of tomorrow that are [like] it. */
    fun tomorrow(topic: Topic, weather: WeatherApi.WeatherData, now: Long, like: (WeatherApi.HourlyEntry) -> Boolean): News =
        hours(topic, Rank.TOMORROW, weather, now, days = 1, like)

    /** From the first such hour of the day to the last; the whole daytime when the hours do not show it. */
    private fun hours(topic: Topic, rank: Rank, weather: WeatherApi.WeatherData, now: Long, days: Int, like: (WeatherApi.HourlyEntry) -> Boolean): News {
        val dates = weather.hourly.map { it.time.substringBefore('T') }
        val date = dates.distinct().getOrNull(days)
        val hits = weather.hourly.indices.filter { dates[it] == date && like(weather.hourly[it]) }
        val from = if (hits.isEmpty()) clock(now, 8, days) else hour(weather, now, hits.first())
        val to = if (hits.isEmpty()) clock(now, 20, days) else hour(weather, now, hits.last() + 1)
        return News(topic, rank, maxOf(from, now), maxOf(to, now))
    }

    /** Ice from the local hour [atHour] on ([BlackIce.risk]). */
    fun ice(weather: WeatherApi.WeatherData, now: Long, atHour: Int): News {
        val index = weather.hourly.indexOfFirst { it.time.substringAfter('T', "").take(2).toIntOrNull() == atHour }.coerceAtLeast(0)
        return hour(weather, now, index).let { News(Topic.ICE, Rank.TODAY, it, it + ICE_MS) }
    }

    fun fog(now: Long, untilHour: Int): News = News(Topic.FOG, Rank.TODAY, now, maxOf(now, clock(now, untilHour)))
}
