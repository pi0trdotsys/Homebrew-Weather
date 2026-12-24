package dev.pi0trdotsys.homebrewweather.widget

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Climate normals, first frost, activity windows, the night sky, commute alerts and the station index. */
class SignalsTest {

    // ---------------------------------------------------------------- climate normals

    /** Ten years of daily highs/lows: a high of 10 and low of 2 on 15 January, 20/10 on 15 July, flat elsewhere. */
    private fun tenYears(): Triple<List<String>, List<Double?>, List<Double?>> {
        val dates = mutableListOf<String>(); val hi = mutableListOf<Double?>(); val lo = mutableListOf<Double?>()
        for (y in 2015..2024) {
            for (m in 1..12) for (d in 1..28) {
                dates += "%04d-%02d-%02d".format(y, m, d)
                hi += if (m == 7) 20.0 else 10.0
                lo += if (m == 7) 10.0 else 2.0
            }
        }
        return Triple(dates, hi, lo)
    }

    @Test
    fun `normals average the same date over the years`() {
        val (d, hi, lo) = tenYears()
        val n = ClimateNormals.compute(d, hi, lo)
        assertNotNull(n)
        assertEquals(10.0, n!!.tmax[ClimateNormals.dayIndex(1, 15)], 1e-9)
        assertEquals(20.0, n.tmax[ClimateNormals.dayIndex(7, 15)], 1e-9)
        assertEquals(2.0, n.tmin[ClimateNormals.dayIndex(1, 15)], 1e-9)
    }

    @Test
    fun `too little history gives no normals`() {
        assertNull(ClimateNormals.compute(listOf("2024-01-01"), listOf(5.0), listOf(1.0)))
    }

    @Test
    fun `the delta is today against the usual, and only a big one is notable`() {
        val (d, hi, lo) = tenYears()
        val n = ClimateNormals.compute(d, hi, lo)!!
        assertEquals(7.0, ClimateNormals.deltaMax(n, "2026-01-15", 17.0), 1e-9)
        assertTrue(ClimateNormals.notable(7.0))
        assertTrue(ClimateNormals.notable(-6.0))
        assertFalse(ClimateNormals.notable(5.9))
        assertFalse(ClimateNormals.notable(Double.NaN))
    }

    @Test
    fun `the first frost is the first day at or below zero this season`() {
        val none = mapOf("2026-10-05" to 4.0, "2026-11-20" to 1.0)
        assertTrue(ClimateNormals.isFirstFrost("2026-11-25", -1.0, none))
        assertFalse("warm night", ClimateNormals.isFirstFrost("2026-11-25", 1.0, none))
        assertFalse("already had one", ClimateNormals.isFirstFrost("2026-11-25", -1.0, none + ("2026-11-10" to -2.0)))
        assertFalse("last winter's does not count... but outside the season window no claim", ClimateNormals.isFirstFrost("2026-02-10", -3.0, none))
        assertFalse("too early in the season to know", ClimateNormals.isFirstFrost("2026-08-20", 0.0, emptyMap()))
        assertTrue("a frost before August belongs to last season", ClimateNormals.isFirstFrost("2026-10-20", -0.5, mapOf("2026-03-01" to -4.0)))
    }

    // ---------------------------------------------------------------- activity windows

    private fun hour(h: Int, temp: Double = 14.0, pop: Int = 0, code: Int = 1, mm: Double = 0.0, gust: Double = 10.0, day: Boolean = true) =
        WeatherApi.HourlyEntry("2026-05-10T%02d:00".format(h), pop, code, temp, day, mm, gust)

    private fun day(vararg bad: Int, from: Int = 6, to: Int = 22) =
        (from until to).map { h -> if (h in bad) hour(h, pop = 80, code = 61, mm = 1.0) else hour(h) }

    @Test
    fun `a run window is the longest dry stretch ahead`() {
        val hours = day(10, 11, 12, 17) // dry 6-10 (4 h), 13-17 (4 h), 18-22 (4 h)
        val w = ActivityWindow.best(hours, Activity.RUN, nowHour = 8)
        assertNotNull(w)
        assertEquals(4, w!!.to - w.from)
    }

    @Test
    fun `hours already gone are not offered`() {
        val w = ActivityWindow.best(day(), Activity.RUN, nowHour = 18)!!
        assertEquals(18, w.from)
        assertEquals(21, w.to)
    }

    @Test
    fun `rain, cold, wind and darkness rule an hour out`() {
        assertNull(ActivityWindow.best(day(*(6..21).toList().toIntArray()), Activity.RUN, 6))
        assertNull(ActivityWindow.best((6..21).map { hour(it, temp = -8.0) }, Activity.RUN, 6))
        assertNull(ActivityWindow.best((6..21).map { hour(it, gust = 70.0) }, Activity.RUN, 6))
        assertNull(ActivityWindow.best((6..21).map { hour(it, day = false) }, Activity.RUN, 6))
        assertNull("unknown temperature is not good", ActivityWindow.best((6..21).map { hour(it, temp = Double.NaN) }, Activity.RUN, 6))
    }

    @Test
    fun `laundry needs a long mid-day stretch, a short one is not enough`() {
        val short = (6..21).map { if (it in 9..11 || it in 13..15) hour(it) else hour(it, pop = 90, code = 61, mm = 1.0) }
        assertNull(ActivityWindow.best(short, Activity.LAUNDRY, 6))
        assertNotNull(ActivityWindow.best((6..21).map { hour(it) }, Activity.LAUNDRY, 6))
    }

    @Test
    fun `off asks for nothing`() {
        assertNull(ActivityWindow.best(day(), Activity.OFF, 6))
    }

    // ---------------------------------------------------------------- the night sky

    @Test
    fun `the moon phase is within a day of the real new and full moons`() {
        assertEquals(NightSky.Phase.NEW, NightSky.phase(1_796_860_800_000L)) // 2026-12-10, new moon on the 9th
        assertEquals(NightSky.Phase.FULL, NightSky.phase(1_798_070_400_000L)) // 2026-12-24, full moon that night
        assertEquals(NightSky.Phase.OTHER, NightSky.phase(1_797_465_600_000L)) // 2026-12-17, first quarter
        assertTrue(NightSky.illumination(1_798_070_400_000L) > 0.95)
        assertTrue(NightSky.illumination(1_796_860_800_000L) < 0.05)
    }

    private fun night(code: Int = 0, hoursCode: Int = 0, isDay: Boolean = false) = WeatherApi.WeatherData(
        isDay = isDay, currentWeatherCode = code, currentTemperature = 3.0,
        daily = listOf(WeatherApi.DailyEntry("2026-12-10", 0, 5.0, 0.0, 0)),
        hourly = (0 until 6).map { WeatherApi.HourlyEntry("2026-12-10T%02d:00".format(it), 0, hoursCode, 3.0, false) },
    )

    @Test
    fun `stargazing needs a dark moon, a dark sky and a clear few hours`() {
        val newMoon = 1_796_860_800_000L
        val fullMoon = 1_798_070_400_000L
        assertTrue(NightSky.stargazing(night(), newMoon))
        assertFalse("bright moon", NightSky.stargazing(night(), fullMoon))
        assertFalse("daytime", NightSky.stargazing(night(isDay = true), newMoon))
        assertFalse("cloud now", NightSky.stargazing(night(code = 3), newMoon))
        assertFalse("cloud later", NightSky.stargazing(night(hoursCode = 3), newMoon))
    }

    // ---------------------------------------------------------------- commute alerts

    private val trip = CommuteWindow(fromHour = 7, hours = 2, weekdaysOnly = true)

    private fun wetAt(vararg hrs: Int, code: Int = 61) = (5..12).map { h ->
        if (h in hrs) WeatherApi.HourlyEntry("2026-05-12T%02d:00".format(h), 80, code, 10.0, true, 1.0)
        else WeatherApi.HourlyEntry("2026-05-12T%02d:00".format(h), 0, 1, 10.0, true, 0.0)
    }

    @Test
    fun `it warns in the lead time before a wet trip`() {
        val a = CommuteAlert.evaluate(trip, wetAt(8), 6 * 60 + 30, 2)
        assertEquals(CommuteAlert.Alert(CommuteAlert.Kind.RAIN, 7, 9), a)
    }

    @Test
    fun `it keeps quiet too early, during the trip, on a dry trip and for rain outside it`() {
        assertNull("too early", CommuteAlert.evaluate(trip, wetAt(8), 4 * 60, 2))
        assertNull("already left", CommuteAlert.evaluate(trip, wetAt(8), 7 * 60, 2))
        assertNull("dry", CommuteAlert.evaluate(trip, wetAt(), 6 * 60 + 30, 2))
        assertNull("rain at noon", CommuteAlert.evaluate(trip, wetAt(11), 6 * 60 + 30, 2))
    }

    @Test
    fun `weekdays only skips the weekend, and the kind follows the worst weather`() {
        assertNull(CommuteAlert.evaluate(trip, wetAt(8), 6 * 60 + 30, 0))
        assertNull(CommuteAlert.evaluate(trip, wetAt(8), 6 * 60 + 30, 6))
        assertNotNull(CommuteAlert.evaluate(trip.copy(weekdaysOnly = false), wetAt(8), 6 * 60 + 30, 6))
        assertEquals(CommuteAlert.Kind.SNOW, CommuteAlert.evaluate(trip, wetAt(8, code = 71), 6 * 60 + 30, 2)!!.kind)
        assertEquals(CommuteAlert.Kind.STORM, CommuteAlert.evaluate(trip, wetAt(8, code = 95), 6 * 60 + 30, 2)!!.kind)
    }

    // ---------------------------------------------------------------- the station index (real response shapes)

    private val stations = """{"Lista stacji pomiarowych":[
        {"Identyfikator stacji":16,"Kod stacji":"DsDziePilsud","Nazwa stacji":"Dzierżoniów, ul. Piłsudskiego","WGS84 φ N":"50.732817","WGS84 λ E":"16.648050","Nazwa miasta":"Dzierżoniów"},
        {"Identyfikator stacji":38,"Nazwa stacji":"Kłodzko","WGS84 φ N":"50.433493","WGS84 λ E":"16.653660","Nazwa miasta":"Kłodzko"},
        {"Identyfikator stacji":99,"WGS84 φ N":"x","WGS84 λ E":"16.0","Nazwa miasta":"broken"}]}"""

    @Test
    fun `stations parse, a broken one is skipped, and the nearest come first`() {
        val list = Smog.parseStations(JSONObject(stations))
        assertEquals(listOf(16, 38), list.map { it.id })
        assertEquals(listOf(16, 38), Smog.nearest(list, 50.70, 16.65).map { it.id })
        assertTrue("Warsaw is nowhere near", Smog.nearest(list, 52.2, 21.0).isEmpty())
    }

    @Test
    fun `the index reads the overall and the dust sub-indices, null when there is none`() {
        val ok = JSONObject("""{"AqIndex":{"Identyfikator stacji pomiarowej":16,"Wartość indeksu":3,"Nazwa kategorii indeksu":"Dostateczny",
            "Wartość indeksu dla wskaźnika PM10":3,"Wartość indeksu dla wskaźnika PM2.5":4,"Wartość indeksu dla wskaźnika SO2":null}}""")
        assertEquals(SmogReading(3, "Dzierżoniów", 4, 3), Smog.parseIndex(ok, "Dzierżoniów"))
        assertNull(Smog.parseIndex(JSONObject("""{"AqIndex":{"Wartość indeksu":null}}"""), "x"))
        assertNull(Smog.parseIndex(JSONObject("{}"), "x"))
    }

    // ---------------------------------------------------------------- on the widget

    private fun base(climate: ClimateNote? = null, smog: SmogReading? = null) = WeatherApi.WeatherData(
        isDay = true, currentWeatherCode = 1, currentTemperature = 12.0, climate = climate, smog = smog,
        daily = listOf(WeatherApi.DailyEntry("2026-05-10", 1, 20.0, 10.0, 0)),
        hourly = (8..20).map { WeatherApi.HourlyEntry("2026-05-10T%02d:00".format(it), 0, 1, 14.0, true, 0.0, 10.0) },
    )

    @Test
    fun `bad air and a big departure from normal reach the widget, in both languages`() {
        val w = base(ClimateNote(deltaMaxC = 8.0), SmogReading(4, "Wrocław"))
        val pl = WidgetContent.notableReadouts(w, PlTexts, nowMillis = ORDINARY_DAY_MS).map { it.plain }
        assertTrue(pl.toString(), "powietrze: złe (Wrocław)" in pl)
        assertTrue(pl.toString(), "o 8° cieplej niż zwykle" in pl)
        val en = WidgetContent.notableReadouts(w, EnTexts, nowMillis = ORDINARY_DAY_MS).map { it.plain }
        assertTrue(en.toString(), "8° warmer than usual" in en)
    }

    @Test
    fun `good air and an ordinary day say nothing in the quiet density, and the switches turn signals off`() {
        val quiet = base(ClimateNote(deltaMaxC = 2.0), SmogReading(1, "Wrocław"))
        assertTrue(WidgetContent.notableReadouts(quiet, PlTexts, nowMillis = ORDINARY_DAY_MS).none { it.glyph == MetaGlyph.SMOG || it.plain.contains("zwykle") })
        val loud = base(ClimateNote(deltaMaxC = 9.0), SmogReading(5, "Wrocław"))
        val off = WidgetContent.notableReadouts(loud, PlTexts, extras = Extras(climate = false, smog = false, night = false), nowMillis = ORDINARY_DAY_MS)
        assertTrue(off.none { it.glyph == MetaGlyph.SMOG || it.plain.contains("zwykle") })
    }

    @Test
    fun `the full density always shows the air, and the chosen activity shows its window`() {
        val w = base(smog = SmogReading(1, "Wrocław"))
        assertTrue(WidgetContent.fullMetaReadouts(w, PlTexts, nowMillis = ORDINARY_DAY_MS).any { it.glyph == MetaGlyph.SMOG })
        val withRun = WidgetContent.notableReadouts(w, PlTexts, nowMillis = 0L, extras = Extras(activity = Activity.RUN))
        assertTrue(withRun.toString(), withRun.any { it.glyph == MetaGlyph.CLOCK && it.plain.startsWith("dobre okno na bieganie") })
    }

    @Test
    fun `the smog alert needs a bad reading in the heating season, once a day`() {
        val bad = SmogReading(4, "Opole")
        assertTrue(Smog.alertDue(bad, 12, false))
        assertTrue(Smog.alertDue(SmogReading(5, "Opole"), 2, false))
        assertFalse("satisfactory is only a line on the widget", Smog.alertDue(SmogReading(3, "Opole"), 12, false))
        assertFalse("not in summer", Smog.alertDue(bad, 7, false))
        assertFalse("already sent", Smog.alertDue(bad, 12, true))
        assertFalse("no reading", Smog.alertDue(null, 12, false))
    }

    @Test
    fun `the smog alert level is the user's to choose, from moderate to very bad`() {
        val moderate = SmogReading(3, "Opole")
        assertFalse(Smog.alertDue(moderate, 12, false))
        assertTrue(Smog.alertDue(moderate, 12, false, fromLevel = 3))
        assertFalse(Smog.alertDue(SmogReading(4, "Opole"), 12, false, fromLevel = 5))
        assertTrue(Smog.alertDue(SmogReading(5, "Opole"), 12, false, fromLevel = 5))
        assertTrue("out-of-range choices are clamped", Smog.alertDue(SmogReading(4, "Opole"), 12, false, fromLevel = 1))
    }

    @Test
    fun `the smog alert names the city and the station, in both languages`() {
        assertTrue(PlTexts.smogAlert("Wrocław", 4, "Opole").contains("Wrocław: powietrze złe"))
        assertTrue(PlTexts.smogAlert("Wrocław", 5, "").contains("bardzo złe"))
        assertTrue(EnTexts.smogAlert("Wrocław", 4, "Opole").contains("air bad"))
    }

    private fun r(tint: MetaTint, v: String = "x") = Readout(MetaGlyph.SUN, v, v, tint)

    @Test
    fun `only two readouts keep their colour, the rest go quiet`() {
        val out = WidgetContent.hushed(listOf(r(MetaTint.AMBER, "a"), r(MetaTint.CYAN, "b"), r(MetaTint.AMBER, "c"), r(MetaTint.GREEN, "d")))
        assertEquals(listOf(MetaTint.AMBER, MetaTint.CYAN, MetaTint.DIM, MetaTint.DIM), out.map { it.tint })
        assertEquals("order and text are kept", listOf("a", "b", "c", "d"), out.map { it.value })
    }

    @Test
    fun `a warning is never quietened and takes one of the two places`() {
        val out = WidgetContent.hushed(listOf(r(MetaTint.AMBER), r(MetaTint.AMBER), r(MetaTint.CRIMSON), r(MetaTint.CRIMSON)))
        assertEquals(listOf(MetaTint.AMBER, MetaTint.AMBER, MetaTint.CRIMSON, MetaTint.CRIMSON), out.map { it.tint })
        val late = WidgetContent.hushed(listOf(r(MetaTint.CRIMSON), r(MetaTint.AMBER), r(MetaTint.CYAN)))
        assertEquals(listOf(MetaTint.CRIMSON, MetaTint.AMBER, MetaTint.DIM), late.map { it.tint })
    }

    @Test
    fun `quiet readouts do not use up the places`() {
        val out = WidgetContent.hushed(listOf(r(MetaTint.DIM), r(MetaTint.DIM), r(MetaTint.AMBER), r(MetaTint.CYAN), r(MetaTint.GREEN)))
        assertEquals(listOf(MetaTint.DIM, MetaTint.DIM, MetaTint.AMBER, MetaTint.CYAN, MetaTint.DIM), out.map { it.tint })
    }
}

class ClimateRecordTest {
    /** Every day of ten years, with a high that grows by a degree a year and a low ten below it. */
    private fun dates() = generateSequence(java.time.LocalDate.of(2016, 1, 1)) { it.plusDays(1) }
        .takeWhile { it.year <= 2025 }.map { it.toString() }.toList()

    @Test
    fun `a high above every high of the date is a warm record, a low below every low a cold one`() {
        val d = dates()
        // highs 20..29 over the years (2025 the warmest), lows 10..19
        val max = d.map { 20.0 + (it.take(4).toInt() - 2016) }
        val min = d.map { 10.0 + (it.take(4).toInt() - 2016) }
        val n = ClimateNormals.compute(d, max, min)!!
        assertEquals(1, ClimateNormals.record(n, "2026-07-15", 31.0, 15.0))
        assertEquals(-1, ClimateNormals.record(n, "2026-07-15", 22.0, 5.0))
        assertEquals(0, ClimateNormals.record(n, "2026-07-15", 25.0, 14.0))
        assertEquals(0, ClimateNormals.record(n, "2026-07-15", Double.NaN, Double.NaN))
    }

    @Test
    fun `the record words exist in both languages`() {
        assertTrue(PlTexts.record(1).isNotBlank() && PlTexts.record(-1).isNotBlank())
        assertTrue(EnTexts.record(1).contains("warmest") && EnTexts.record(-1).contains("coldest"))
        assertEquals("rekord", PlTexts.recordShort(1))
    }
}
