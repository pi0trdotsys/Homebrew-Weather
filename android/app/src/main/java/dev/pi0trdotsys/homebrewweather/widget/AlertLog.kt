package dev.pi0trdotsys.homebrewweather.widget

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

private const val HOUR_MS = 3_600_000L

/** What an alert is about, whoever says it: the forecast, the radar, the met office or the trip to work. */
enum class Topic(
    /** Spells less than this far apart are one: a shower that pauses, a storm the next forecast moves by an hour. */
    val slackMs: Long = 0L,
) {
    RAIN(HOUR_MS),
    RAIN_END(HOUR_MS),
    STORM(HOUR_MS),
    HAIL(HOUR_MS),
    WIND(HOUR_MS),
    HEAT(HOUR_MS),
    COLD(HOUR_MS),
    FOG(HOUR_MS),
    ICE(HOUR_MS),

    // About a whole day rather than a moment in it: once per place and day.
    BRIEF, EVENING, SWING, AIR, UV, POLLEN, LAUNDRY,

    /** An official warning about something no other alert speaks of. */
    OTHER,
}

/** How much an alert is worth. Of two about the same thing, the second goes out only if it is worth more than the first. */
enum class Rank {
    /** The silent countdown card, written down only when it is swiped away. It never stands in for an alert. */
    CARD,

    /** Something today is or reaches, said once a day. */
    TODAY,

    /** Said the evening before. */
    TOMORROW,

    /** Rain about to start or to stop, by the forecast or the radar. */
    SOON,

    /** Rain at the time of the user's own trip. */
    TRIP,

    /** A heavy core on the radar, maybe a storm. */
    RADAR_STORM,

    /** Read off the forecast by this app: storm, hail, wind, heat. */
    WARNING,

    /** The met office's own. */
    OFFICIAL,
}

/** One piece of news: about what, how much it is worth and when it happens, [from] to [to] in epoch ms. */
data class News(
    val topic: Topic,
    val rank: Rank,
    val from: Long,
    val to: Long,
    /** Which official warning, or which trip, this is. */
    val key: String? = null,
    /** The strongest gust it speaks of, km/h. */
    val gustKmh: Int? = null,
    /** Rain that comes with thunder. */
    val thunder: Boolean = false,
) {
    /** Whether the two happen at the same time, give or take [slackMs]. */
    fun meets(other: News, slackMs: Long = minOf(topic.slackMs, other.topic.slackMs)): Boolean =
        from < other.to + slackMs && other.from < to + slackMs
}

/** A piece of [news] that went out: for which place, when, and as which notification ([id]; 0 once it has left the shade). */
data class Said(
    val news: News,
    val place: WidgetCity,
    val at: Long,
    val id: Int,
    /** Not an alert: the countdown card about this rain was swiped away. */
    val dismissed: Boolean = false,
    /** What the countdown card goes on showing of the alert: which trip it was about, and the tone's closing line. */
    val note: String? = null,
    val tail: String? = null,
)

/**
 * What has already been said, so that one thing the weather does in one place is one notification.
 *
 * Every alert has its own rule for when it is due and its own memory of having gone out ([NotifStatePrefs]), kept per widget.
 * That was not enough: one shower could ring as "rain in 30 min", from the radar, for the way to work and once more for each
 * widget with the same town, and lie in the shade next to a card counting down to it. So whatever is due is also held
 * against this log, which knows nothing of widgets and sources, only of places, times and what really went out:
 *
 * - an alert about something already said there stays home, unless it is worth more ([Rank]);
 * - when it is worth more it rings, and the one it makes out of date leaves the shade.
 *
 * Missing a storm is worse than hearing of it twice, so in doubt it rings: an official warning is held back only by itself
 * and does not silence a storm for long, and nothing that was merely seen, or that the system did not show, counts as said.
 *
 * The object is also the lock: a check and what it posts happen under it, so two refreshes at once cannot both find an alert
 * unsaid. Nothing slow (no network) may run inside. The rules are pure; see AlertLogTest and OneAlertPerEventTest.
 */
object AlertLog {

    /**
     * Said this recently, it is fresh in mind: an alert for a trip need not ring for it, the brief leaves it out, and a storm in
     * an official warning's hours is no news.
     */
    const val RECENT_MS = 3 * HOUR_MS

    /** Gusts this much stronger than what was said are news again. */
    const val GUST_SLACK_KMH = 15

    private const val KEEP_MS = 24 * HOUR_MS
    private const val KEEP_MAX = 150

    /** "Here" is rarely further than this from the saved town it is in. */
    private const val HERE_KM = 5.0
    private const val TOWN_KM = 10.0
    private const val CITY_KM = 25.0

    /**
     * Whether two places are one as far as alerts go: the same entry on two widgets, one town picked in two searches, or the
     * followed location and the town it is in.
     */
    fun samePlace(a: WidgetCity, b: WidgetCity): Boolean {
        val km = Smog.distanceKm(a.lat, a.lon, b.lat, b.lon)
        val here = a.isLive || b.isLive
        if (a.name.trim().equals(b.name.trim(), ignoreCase = true) && km < (if (here) CITY_KM else TOWN_KM)) return true
        return if (here) km < HERE_KM else Places.same(a, b)
    }

    /** What was [told] speaks for gusts as strong as those in [other], or as good as. */
    private fun strongEnough(told: News, other: News): Boolean =
        told.gustKmh == null || other.gustKmh == null || other.gustKmh <= told.gustKmh + GUST_SLACK_KMH

    /** Whether [said], about the same place, makes [news] old news at [now]. */
    private fun covers(said: Said, news: News, now: Long): Boolean {
        if (said.dismissed) return false
        val old = said.news
        // The rain of a storm is not news once the storm is. An official warning runs for hours on end, so it speaks only for
        // rain that comes with thunder; one from the evening before is too long ago to speak for any.
        val itsRain = old.topic == Topic.STORM && news.topic == Topic.RAIN &&
            old.rank > Rank.TOMORROW && (old.rank < Rank.OFFICIAL || news.thunder)
        return when {
            news.rank == Rank.OFFICIAL -> old.key == news.key
            news.rank == Rank.TRIP && old.rank == Rank.TRIP -> old.key == news.key
            old.topic != news.topic && !itsRain -> false
            !(if (itsRain) old.meets(news, slackMs = 0L) else old.meets(news)) -> false
            // Asked for on purpose, and timed: only what was said just now can stand in for it.
            news.rank == Rank.TRIP -> now - said.at <= RECENT_MS
            // "Storms from noon to eleven", read out in the morning, does not say that one is coming at eight.
            old.rank == Rank.OFFICIAL && news.rank > Rank.TRIP && news.topic in setOf(Topic.STORM, Topic.HAIL) -> now - said.at <= RECENT_MS
            else -> old.rank >= news.rank && strongEnough(old, news)
        }
    }

    fun isOldNews(log: List<Said>, news: News, place: WidgetCity, now: Long): Boolean =
        log.any { samePlace(it.place, place) && covers(it, news, now) }

    /** Whether an alert of its own has said it within the last [RECENT_MS]: then the morning brief need not. */
    fun isFresh(log: List<Said>, news: News, place: WidgetCity, now: Long): Boolean = log.any {
        val speaks = it.news.topic == news.topic || (news.topic == Topic.RAIN && it.news.topic in setOf(Topic.RAIN_END, Topic.STORM))
        !it.dismissed && now - it.at <= RECENT_MS && speaks && samePlace(it.place, place) && it.news.meets(news)
    }

    /** Whether nobody has spoken of the trip [news] yet, but an alert about its rain is in the shade, for the trip to be added to. */
    fun canJoin(log: List<Said>, news: News, place: WidgetCity): Boolean {
        val here = log.filter { samePlace(it.place, place) }
        return here.none { it.news.key == news.key } && here.any { it.id != 0 && it.news.topic == Topic.RAIN && it.news.meets(news) }
    }

    /**
     * What [news] makes out of date: alerts still in the shade about the same thing that are worth no more, or are over, and
     * an official warning the met office has since replaced, which is one that is no longer [listed]. An alert about two
     * things at once (a storm and its gusts) stays until each is said anew or over.
     */
    fun outdatedBy(log: List<Said>, news: List<News>, place: WidgetCity, now: Long, listed: Set<String> = emptySet()): List<Said> {
        val old = log.filter { said -> said.id != 0 && samePlace(said.place, place) && news.any { replaces(it, said.news, now, listed) } }
        return old.filter { one -> log.none { it.id == one.id && it !in old && it.news.to > now } }
    }

    private fun replaces(news: News, old: News, now: Long, listed: Set<String>): Boolean {
        val rain = setOf(Topic.RAIN, Topic.RAIN_END)
        val over = old.to <= now
        return when {
            old.topic != news.topic && !(old.topic in rain && news.topic in rain) -> false
            !old.meets(news) && !over -> false
            old.rank == Rank.OFFICIAL -> news.rank == Rank.OFFICIAL && old.key !in listed
            // That it stops is news about the rain said before; that it starts is not news about its end.
            old.topic != news.topic -> over || news.topic == Topic.RAIN_END
            else -> over || (old.rank <= news.rank && strongEnough(news, old))
        }
    }

    /**
     * Keeps the rain, or the storms ([topic]), already announced in step with the forecast: [spell] is the one going on or the
     * next in sight. What was announced lasts for as long as it really does and is over when it stops, so the next shower, or
     * the next storm, is measured against that and not against what was expected when this one began.
     */
    fun follow(log: List<Said>, place: WidgetCity, topic: Topic, spell: News?, now: Long): List<Said> {
        val ongoing = spell != null && spell.from <= now
        return log.map { said ->
            // A trip keeps its hours whatever falls in them, and an official warning those it was issued for.
            if (said.news.topic != topic || said.news.rank in setOf(Rank.TRIP, Rank.OFFICIAL) || !samePlace(said.place, place)) return@map said
            val old = said.news
            // An hour late is still the same one; after that a calm sky means it has passed.
            val real = if (!ongoing && now > old.from + topic.slackMs && now < old.to) old.copy(to = now) else old
            said.copy(news = if (spell != null && real.meets(spell)) real.copy(from = minOf(real.from, spell.from), to = spell.to) else real)
        }
    }

    /**
     * Adds the [rain] in sight when it has been spoken of, only not as rain: as a trip in it, or as its storm. From here on it
     * is followed like any other, so it does not ring anew after a pause.
     */
    fun withRainOf(log: List<Said>, place: WidgetCity, rain: News?, now: Long): List<Said> {
        if (rain == null) return log
        val here = log.filter { !it.dismissed && samePlace(it.place, place) }
        if (here.any { it.news.topic == Topic.RAIN && it.news.rank != Rank.TRIP && it.news.meets(rain) }) return log
        here.lastOrNull { it.news.rank == Rank.TRIP && it.news.meets(rain) }?.let { return log + it.copy(news = rain, note = null) }
        // The storm's own notification is not about this rain, so it is not the one to go when the rain is announced.
        return here.lastOrNull { it.news.topic == Topic.STORM && covers(it, rain, now) }?.let { log + Said(rain, place, it.at, id = 0) } ?: log
    }

    /** The log with [news] added, which went out at [now] as [id]; [gone] have left the shade for it. */
    fun after(
        log: List<Said>, news: List<News>, place: WidgetCity, now: Long, id: Int,
        gone: List<Said> = emptyList(), note: String? = null, tail: String? = null,
    ): List<Said> = log.filter { maxOf(it.news.to, it.at) > now - KEEP_MS }
        .map { if (it in gone || it.id == id) it.copy(id = 0) else it }
        .plus(news.map { Said(it, place, now, id, note = note, tail = tail) })
        .takeLast(KEEP_MAX)

    // ---- storage ---------------------------------------------------------------------------------

    fun load(context: Context): List<Said> = decode(NotifStatePrefs.said(context))

    fun save(context: Context, log: List<Said>) = NotifStatePrefs.setSaid(context, encode(log))

    fun encode(log: List<Said>): String = JSONArray().apply {
        log.forEach { s ->
            put(
                JSONObject().put("topic", s.news.topic.name).put("rank", s.news.rank.name)
                    .put("from", s.news.from).put("to", s.news.to)
                    .putOpt("key", s.news.key).putOpt("gust", s.news.gustKmh).put("thunder", s.news.thunder)
                    .put("place", JSONObject(s.place.toJson())).put("at", s.at).put("id", s.id)
                    .put("dismissed", s.dismissed).putOpt("note", s.note).putOpt("tail", s.tail),
            )
        }
    }.toString()

    /** What cannot be read, from an older or a newer version, is left out: better said twice than never. */
    fun decode(raw: String?): List<Said> {
        val array = try { JSONArray(raw.orEmpty().ifBlank { "[]" }) } catch (e: Exception) { return emptyList() }
        return (0 until array.length()).mapNotNull { i ->
            try {
                val o = array.getJSONObject(i)
                fun text(name: String) = o.optString(name).ifEmpty { null }
                Said(
                    News(
                        Topic.valueOf(o.getString("topic")), Rank.valueOf(o.getString("rank")), o.getLong("from"), o.getLong("to"),
                        key = text("key"), gustKmh = if (o.has("gust")) o.getInt("gust") else null, thunder = o.optBoolean("thunder"),
                    ),
                    WidgetCity.fromJson(o.getJSONObject("place").toString()) ?: return@mapNotNull null,
                    o.getLong("at"), o.getInt("id"), o.optBoolean("dismissed"), text("note"), text("tail"),
                )
            } catch (e: Exception) {
                null
            }
        }
    }
}
