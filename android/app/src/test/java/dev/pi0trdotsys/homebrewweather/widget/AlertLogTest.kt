package dev.pi0trdotsys.homebrewweather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules of [AlertLog] one by one; OneAlertPerEventTest shows them at work over a day. */
class AlertLogTest {

    private val kielce = WidgetCity(50.8703, 20.6275, "Kielce")
    private val krakow = WidgetCity(50.0614, 19.9366, "Kraków")

    /** [h] o'clock, in hours from an arbitrary midnight. */
    private fun h(h: Double) = 1_800_000_000_000L + (h * 3_600_000).toLong()
    private fun news(topic: Topic, rank: Rank, from: Double, to: Double, key: String? = null, gust: Int? = null, thunder: Boolean = false) =
        News(topic, rank, h(from), h(to), key, gust, thunder)
    private fun said(news: News, at: Double = 10.0, id: Int = 1, place: WidgetCity = kielce) = Said(news, place, h(at), id)
    private fun isOld(news: News, vararg log: Said, now: Double = 12.0) = AlertLog.isOldNews(log.toList(), news, kielce, h(now))

    // ---- places ---------------------------------------------------------------------------------

    @Test
    fun `one town is one place, however it got onto a widget`() {
        assertTrue(AlertLog.samePlace(kielce, kielce.copy()))
        assertTrue("two searches, two sets of coordinates", AlertLog.samePlace(kielce, WidgetCity(50.8333, 20.6667, "kielce ")))
        assertTrue("here, in it", AlertLog.samePlace(kielce, WidgetCity(50.8891, 20.6512, "Kielce", isLive = true)))
        assertTrue("here, under a district's name", AlertLog.samePlace(WidgetCity(50.8812, 20.6401, "Szydłówek", isLive = true), kielce))
    }

    @Test
    fun `two towns are two places, even with one name`() {
        assertFalse(AlertLog.samePlace(kielce, krakow))
        assertFalse("here, in another town", AlertLog.samePlace(kielce, krakow.copy(isLive = true)))
        assertFalse(AlertLog.samePlace(WidgetCity(50.30, 21.90, "Kamień"), WidgetCity(53.80, 16.10, "Kamień")))
        assertFalse("saved apart on purpose", AlertLog.samePlace(WidgetCity(50.88, 20.64, "Dom"), WidgetCity(50.85, 20.60, "Praca")))
        assertFalse(isOld(news(Topic.RAIN, Rank.SOON, 13.0, 14.0), said(news(Topic.RAIN, Rank.SOON, 13.0, 14.0), place = krakow)))
    }

    // ---- what is old news -----------------------------------------------------------------------

    @Test
    fun `the same thing at the same time is old news unless it is worth more`() {
        val soon = news(Topic.WIND, Rank.TODAY, 14.0, 19.0)
        assertTrue(isOld(soon, said(soon)))
        assertTrue(isOld(soon, said(soon.copy(rank = Rank.WARNING))))
        assertFalse(isOld(soon.copy(rank = Rank.WARNING), said(soon)))
        assertFalse("another thing", isOld(news(Topic.HEAT, Rank.TODAY, 14.0, 19.0), said(soon)))
    }

    @Test
    fun `an hour apart is another shower, less than that is a pause`() {
        val rain = said(news(Topic.RAIN, Rank.SOON, 13.0, 14.0))
        assertTrue(isOld(news(Topic.RAIN, Rank.SOON, 14.9, 16.0), rain))
        assertFalse(isOld(news(Topic.RAIN, Rank.SOON, 15.1, 16.0), rain))
    }

    @Test
    fun `an official warning is held back only by itself`() {
        val official = news(Topic.STORM, Rank.OFFICIAL, 14.0, 19.0, key = "Sk1")
        assertTrue(isOld(official, said(official)))
        assertFalse(isOld(official.copy(key = "Sk2"), said(official)))
        assertFalse(isOld(official, said(news(Topic.STORM, Rank.WARNING, 14.0, 19.0))))
    }

    @Test
    fun `an official warning stands in for the storm the forecast sees only while it is fresh in mind`() {
        val official = said(news(Topic.STORM, Rank.OFFICIAL, 13.0, 23.0, key = "Sk1"), at = 7.0)
        val storm = news(Topic.STORM, Rank.WARNING, 20.0, 21.0)
        assertTrue(isOld(storm, official, now = 10.0))
        assertFalse(isOld(storm, official, now = 10.1))
        assertFalse("nor the one on the radar", isOld(storm.copy(rank = Rank.RADAR_STORM), official, now = 19.5))
        assertTrue("wind goes on for as long as the warning says", isOld(news(Topic.WIND, Rank.WARNING, 20.0, 21.0), said(news(Topic.WIND, Rank.OFFICIAL, 13.0, 23.0, key = "Sk2"), at = 7.0), now = 19.5))
    }

    @Test
    fun `much stronger gusts are news again`() {
        val warned = said(news(Topic.WIND, Rank.WARNING, 14.0, 19.0, gust = 80))
        assertTrue(isOld(news(Topic.WIND, Rank.WARNING, 14.0, 19.0, gust = 80 + AlertLog.GUST_SLACK_KMH), warned))
        assertFalse(isOld(news(Topic.WIND, Rank.WARNING, 14.0, 19.0, gust = 81 + AlertLog.GUST_SLACK_KMH), warned))
    }

    @Test
    fun `a storm speaks for its rain, not for the shower before it`() {
        val storm = said(news(Topic.STORM, Rank.WARNING, 16.0, 17.0))
        assertTrue(isOld(news(Topic.RAIN, Rank.SOON, 15.5, 18.0), storm))
        assertFalse(isOld(news(Topic.RAIN, Rank.SOON, 14.0, 15.5), storm))
        assertFalse("said last evening, it is no heads-up", isOld(news(Topic.RAIN, Rank.SOON, 15.5, 18.0), said(news(Topic.STORM, Rank.TOMORROW, 16.0, 17.0))))
    }

    @Test
    fun `an official storm warning, hours long, speaks only for rain with thunder`() {
        val official = said(news(Topic.STORM, Rank.OFFICIAL, 10.0, 22.0, key = "Sk1"))
        assertFalse(isOld(news(Topic.RAIN, Rank.SOON, 13.0, 14.0), official))
        assertTrue(isOld(news(Topic.RAIN, Rank.SOON, 13.0, 14.0, thunder = true), official))
    }

    @Test
    fun `a trip rings for rain announced long ago, not for rain just announced`() {
        val trip = news(Topic.RAIN, Rank.TRIP, 13.0, 15.0, key = "trip 13")
        val rain = news(Topic.RAIN, Rank.SOON, 9.0, 18.0)
        assertTrue(isOld(trip, said(rain, at = 11.0)))
        assertFalse(isOld(trip, said(rain, at = 8.5)))
        assertTrue("the same trip", isOld(trip, said(trip, at = 8.5)))
        assertFalse("the way back", isOld(trip, said(trip.copy(key = "trip 17"), at = 11.0)))
    }

    @Test
    fun `swiping the silent card away is not having been told`() {
        val rain = news(Topic.RAIN, Rank.SOON, 13.0, 14.0)
        assertFalse(isOld(rain, said(rain.copy(rank = Rank.CARD), id = 0).copy(dismissed = true)))
    }

    // ---- what leaves the shade ------------------------------------------------------------------

    private fun gone(news: List<News>, vararg log: Said, now: Double = 12.0, listed: Set<String> = emptySet()) =
        AlertLog.outdatedBy(log.toList(), news, kielce, h(now), listed).map { it.id }.distinct()

    @Test
    fun `a new alert takes the place of what it makes out of date`() {
        val derived = said(news(Topic.STORM, Rank.WARNING, 15.0, 16.0), id = 11)
        val official = news(Topic.STORM, Rank.OFFICIAL, 14.0, 19.0, key = "Sk1")
        assertEquals(listOf(11), gone(listOf(official), derived))
        assertEquals("a lesser one does not", emptyList<Int>(), gone(listOf(news(Topic.WIND, Rank.TODAY, 14.0, 19.0)), said(news(Topic.WIND, Rank.WARNING, 14.0, 19.0), id = 12)))
        assertEquals("nor one about another town", emptyList<Int>(), gone(listOf(official), derived.copy(place = krakow)))
        assertEquals("nor one about tonight", emptyList<Int>(), gone(listOf(official), said(news(Topic.STORM, Rank.WARNING, 21.0, 22.0), id = 11)))
    }

    @Test
    fun `an official warning stays until the met office takes it back`() {
        val first = said(news(Topic.STORM, Rank.OFFICIAL, 14.0, 19.0, key = "Sk1"), id = 40)
        val second = news(Topic.STORM, Rank.OFFICIAL, 15.0, 21.0, key = "Sk2")
        assertEquals(emptyList<Int>(), gone(listOf(second), first, listed = setOf("Sk1", "Sk2")))
        assertEquals(listOf(40), gone(listOf(second), first, listed = setOf("Sk2")))
        assertEquals(emptyList<Int>(), gone(listOf(news(Topic.STORM, Rank.WARNING, 15.0, 16.0)), first))
    }

    @Test
    fun `a warning of a storm and its gusts stays until neither is worth reading`() {
        val both = arrayOf(said(news(Topic.STORM, Rank.WARNING, 15.0, 16.0), id = 11), said(news(Topic.WIND, Rank.WARNING, 15.0, 18.0, gust = 90), id = 11))
        val official = news(Topic.STORM, Rank.OFFICIAL, 14.0, 19.0, key = "Sk1")
        assertEquals("the official one says nothing of wind", emptyList<Int>(), gone(listOf(official), *both))
        assertEquals(listOf(11), gone(listOf(official, official.copy(topic = Topic.WIND, gustKmh = 85)), *both))
        assertEquals("the next storm, with that one over", listOf(11), gone(listOf(news(Topic.STORM, Rank.WARNING, 21.0, 22.0)), *both, now = 18.5))
    }

    // ---- keeping up with the forecast -----------------------------------------------------------

    private fun followed(said: Said, spell: News?, now: Double) =
        AlertLog.follow(listOf(said), kielce, said.news.topic, spell, h(now)).single().news.let { it.from to it.to }

    @Test
    fun `what was announced lasts as long as it really does`() {
        val rain = said(news(Topic.RAIN, Rank.SOON, 13.0, 14.0))
        assertEquals("longer", h(13.0) to h(17.0), followed(rain, news(Topic.RAIN, Rank.SOON, 13.5, 17.0), now = 13.5))
        assertEquals("a pause", h(13.0) to h(15.0), followed(rain, news(Topic.RAIN, Rank.SOON, 14.5, 15.0), now = 14.2))
        assertEquals("still to come, and gone from one forecast", h(13.0) to h(14.0), followed(rain, null, now = 12.5))
        assertEquals("the next one is another", h(13.0) to h(14.0), followed(rain, news(Topic.RAIN, Rank.SOON, 16.0, 17.0), now = 14.5))
    }

    @Test
    fun `what has stopped is over, whatever was expected`() {
        val storm = said(news(Topic.STORM, Rank.WARNING, 13.0, 20.0))
        assertEquals(h(13.0) to h(14.5), followed(storm, null, now = 14.5))
        assertEquals(h(13.0) to h(14.5), followed(storm, news(Topic.STORM, Rank.WARNING, 19.0, 20.0), now = 14.5))
        assertEquals("within the hour it may only be late", h(13.0) to h(20.0), followed(storm, null, now = 13.5))
    }

    @Test
    fun `an official warning and a trip keep their hours`() {
        val official = said(news(Topic.STORM, Rank.OFFICIAL, 13.0, 20.0, key = "Sk1"))
        assertEquals(h(13.0) to h(20.0), followed(official, null, now = 15.0))
        val trip = said(news(Topic.RAIN, Rank.TRIP, 13.0, 15.0, key = "trip 13"))
        assertEquals(h(13.0) to h(15.0), followed(trip, news(Topic.RAIN, Rank.SOON, 12.0, 18.0), now = 12.0))
    }

    @Test
    fun `rain spoken of only as a trip or a storm is from then on followed as rain`() {
        val rain = news(Topic.RAIN, Rank.SOON, 12.5, 14.0, thunder = true)
        val trip = said(news(Topic.RAIN, Rank.TRIP, 13.0, 15.0, key = "trip 13"), id = 27)
        assertEquals(listOf(27), AlertLog.withRainOf(listOf(trip), kielce, rain, h(12.0)).drop(1).map { it.id })
        val storm = said(news(Topic.STORM, Rank.WARNING, 13.0, 14.0), id = 11)
        val withRain = AlertLog.withRainOf(listOf(storm), kielce, rain, h(12.0))
        assertEquals("the storm's own entry is not the rain's to take away", listOf(0), withRain.drop(1).map { it.id })
        assertEquals("once is enough", withRain, AlertLog.withRainOf(withRain, kielce, rain, h(12.2)))
        assertEquals("not any rain", listOf(storm), AlertLog.withRainOf(listOf(storm), kielce, news(Topic.RAIN, Rank.SOON, 15.0, 16.0), h(12.0)))
    }

    // ---- memory ---------------------------------------------------------------------------------

    @Test
    fun `what is written down is read back whole`() {
        val log = listOf(
            said(news(Topic.STORM, Rank.OFFICIAL, 14.0, 19.0, key = "Sk1")),
            said(news(Topic.WIND, Rank.WARNING, 14.0, 19.0, gust = 85), place = krakow.copy(isLive = true)),
            Said(news(Topic.RAIN, Rank.TRIP, 13.0, 15.0, key = "trip 13", thunder = true), kielce, h(12.0), id = 0, dismissed = true, note = "w drodze 13–15", tail = "weź \"parasol\"\ni kurtkę"),
        )
        assertEquals(log, AlertLog.decode(AlertLog.encode(log)))
    }

    @Test
    fun `what cannot be read is as if never said`() {
        assertEquals(emptyList<Said>(), AlertLog.decode(null))
        assertEquals(emptyList<Said>(), AlertLog.decode("{not json"))
        val one = said(news(Topic.RAIN, Rank.SOON, 13.0, 14.0))
        val fromTheFuture = AlertLog.encode(listOf(one, one)).replaceFirst("\"RAIN\"", "\"TORNADO\"")
        assertEquals(listOf(one), AlertLog.decode(fromTheFuture))
    }

    @Test
    fun `yesterday is forgotten, and an id in the shade belongs to the last alert with it`() {
        val old = said(news(Topic.RAIN, Rank.SOON, -14.0, -13.0), at = -14.5)
        val morning = said(news(Topic.RAIN, Rank.SOON, 9.0, 10.0), at = 8.5, id = 2)
        val log = AlertLog.after(listOf(old, morning), listOf(news(Topic.RAIN, Rank.SOON, 13.0, 14.0)), kielce, h(12.5), id = 2)
        assertEquals(listOf(h(9.0) to 0, h(13.0) to 2), log.map { it.news.from to it.id })
    }
}
