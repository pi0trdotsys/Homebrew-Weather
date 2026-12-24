package dev.pi0trdotsys.homebrewweather.widget

import java.util.TimeZone
import java.util.concurrent.CyclicBarrier
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * One thing the weather does in one place is one notification. Each test lives through a stretch of a day with the real rules
 * ([WeatherNotifier.evaluate] and the countdown card), refreshing the way the background worker does, and counts what rang and
 * what lay in the shade at any one moment.
 */
class OneAlertPerEventTest {

    private val warsaw = TimeZone.getTimeZone("Europe/Warsaw")
    private val zoneBefore = TimeZone.getDefault()
    private val context = MemoryContext()
    private val sky = Weather(warsaw)

    private val kielce = WidgetCity(50.8703, 20.6275, "Kielce")
    private val here = WidgetCity(50.8891, 20.6512, "Kielce", isLive = true) // the phone, 2.7 km from the centre
    private val krakow = WidgetCity(50.0614, 19.9366, "Kraków")

    private val shown = LinkedHashMap<Int, LiveNotifications.Source>()
    private lateinit var phone: AlertPhone

    // An ordinary November Wednesday: too warm for frost, and most tests stay clear of the brief (7 to 10) and the evening.
    private fun t(clock: String) = at(warsaw, "2026-11-18T$clock")
    private fun between(from: String, to: String): (Long) -> Boolean = { it in t(from) until t(to) }
    private fun rain(vararg spells: Pair<String, String>, mm: Double = 0.5) {
        val wet = spells.map { between(it.first, it.second) }
        sky.mm = { time -> if (wet.any { it(time) }) mm else 0.0 }
    }

    @Before
    fun setUp() {
        TimeZone.setDefault(warsaw)
        context.set("settings:lang", "pl")
        context.set("settings:tone", "clean")
        phone = AlertPhone(t("11:00"))
        WeatherNotifier.system = phone
        LiveNotifications.debugSources = emptyList()
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(zoneBefore)
        WeatherNotifier.system = AndroidAlertSystem
        LiveNotifications.debugSources = null
    }

    /** What one render of a widget does: the alerts, then the card, from the same fresh forecast. */
    private fun refresh(widget: Int, city: WidgetCity, forecast: WeatherApi.WeatherData = sky.forecast(phone.time)) {
        WeatherNotifier.evaluate(context, widget, city, forecast)
        synchronized(shown) {
            shown[widget] = LiveNotifications.Source(city, forecast, phone.time)
            LiveNotifications.debugSources = shown.values.toList()
        }
        LiveNotifications.LiveRain.refresh(context)
    }

    private fun live(from: String, to: String, widgets: Map<Int, WidgetCity> = mapOf(1 to kielce), every: Int = 10, look: () -> Unit = {}) {
        phone.time = t(from) + 20_000L // a refresh is never on the minute
        while (phone.time < t(to)) {
            widgets.forEach { (id, city) -> refresh(id, city) }
            look()
            phone.time += every * 60_000L
        }
    }

    private fun texts(alerts: Collection<Alert>) = alerts.joinToString("\n") { "[${it.channelId} ${it.id}] ${it.title}: ${it.text}" }
    private fun rang(times: Int) = assertEquals("rang:\n${texts(phone.rang)}\n", times, phone.rang.size)
    private fun atMostOneEntry() = assertTrue(
        "${WeatherApi.localMinuteIso(phone.time, 3600)}, in the shade at once:\n${texts(phone.shade.values)}\n", phone.shade.size <= 1,
    )
    private fun warnings() = phone.shade.values.filter { it.channelId == "severe_alerts" }

    // ---- rain in an hour, and rain that goes on -------------------------------------------------

    @Test
    fun `rain in an hour rings once and is one entry, from the countdown to the last drop`() {
        rain("13:00" to "14:15")
        live("11:30", "15:30") { atMostOneEntry() }
        rang(1)
        assertTrue(texts(phone.rang), phone.rang.single().let { "Kielce" in it.title + it.text && "eszcz za ok. 30 min" in it.title + it.text })
        assertTrue("nothing left once it is dry:\n${texts(phone.shade.values)}", phone.shade.isEmpty())
    }

    @Test
    fun `the alert keeps its half an hour's notice, and its sound`() {
        rain("13:00" to "14:15")
        live("11:30", "12:29", every = 5)
        rang(0)
        live("12:30", "12:31")
        rang(1)
        assertEquals("rain_alerts", phone.rang.single().channelId)
        assertFalse(phone.rang.single().quiet)
    }

    @Test
    fun `long rain says when it starts and when it is about to stop, in the same entry`() {
        rain("13:00" to "17:00")
        live("11:30", "18:30") { atMostOneEntry() }
        rang(2)
        assertTrue(texts(phone.rang), phone.rang[1].let { "koniec" in it.title || "przestanie" in (it.title + it.text).lowercase() })
    }

    @Test
    fun `rain that pauses is still the same rain`() {
        rain("13:00" to "13:30", "14:15" to "14:45", "15:30" to "16:00")
        live("11:30", "17:00") { atMostOneEntry() }
        rang(1)
    }

    @Test
    fun `new rain after more than a dry hour rings again`() {
        rain("13:00" to "13:30", "15:30" to "16:15")
        live("11:30", "17:00") { atMostOneEntry() }
        rang(2)
    }

    @Test
    fun `rain that the forecast takes back and brings again is announced once`() {
        rain("13:00" to "14:15")
        live("12:30", "12:31")
        rain()
        live("12:40", "12:41")
        assertTrue("nothing to say about rain that is not coming:\n${texts(phone.shade.values)}", phone.shade.isEmpty())
        rain("13:15" to "14:15")
        live("12:50", "15:00") { atMostOneEntry() }
        rang(1)
    }

    @Test
    fun `snow is called snow in the one entry too`() {
        rain("13:00" to "14:15")
        sky.code = { if (between("13:00", "15:00")(it)) 73 else 3 }
        live("11:30", "13:30") { atMostOneEntry() }
        rang(1)
        assertTrue(texts(phone.rang), "nieg za ok. 30 min" in phone.rang.single().let { it.title + it.text })
        assertFalse(texts(phone.shade.values), "Pada" in phone.shade.values.single().title)
    }

    // ---- one place, however many times it is on the home screen ---------------------------------

    @Test
    fun `two widgets with the same city ring once`() {
        rain("13:00" to "14:15")
        live("11:30", "15:30", widgets = mapOf(1 to kielce, 2 to kielce)) { atMostOneEntry() }
        rang(1)
    }

    @Test
    fun `the followed location and the same city saved by hand are one place`() {
        rain("13:00" to "14:15")
        live("11:30", "15:30", widgets = mapOf(1 to here, 2 to kielce)) { atMostOneEntry() }
        rang(1)
    }

    @Test
    fun `the followed location in another town is another place`() {
        rain("13:00" to "14:15")
        val away = here.copy(lat = krakow.lat, lon = krakow.lon, name = "Kraków")
        live("11:30", "15:30", widgets = mapOf(1 to away, 2 to kielce))
        rang(2)
    }

    @Test
    fun `two refreshes at the same moment ring once`() {
        rain("13:00" to "14:15")
        val forecast = sky.forecast(t("12:35"))
        repeat(20) { round ->
            val fresh = MemoryContext().also { it.set("settings:lang", "pl"); it.slowMs = 1 }
            phone = AlertPhone(t("12:35")).also { WeatherNotifier.system = it }
            val start = CyclicBarrier(2)
            listOf(Thread { start.await(); WeatherNotifier.evaluate(fresh, 1, kielce, forecast) }, Thread { start.await(); WeatherNotifier.evaluate(fresh, 1, kielce, forecast) })
                .onEach { it.start() }.forEach { it.join() }
            assertEquals("round $round, rang:\n${texts(phone.rang)}\n", 1, phone.rang.size)
        }
    }

    @Test
    fun `another widget's refresh with an older, dry forecast does not take away what has just rung`() {
        val dry = sky.forecast(t("12:20"))
        rain("13:00" to "14:15")
        phone.time = t("12:35")
        WeatherNotifier.evaluate(context, 1, kielce, sky.forecast(phone.time))
        // The first widget stores its forecast only after its alerts have gone out.
        LiveNotifications.debugSources = listOf(LiveNotifications.Source(kielce, dry, t("12:20")), LiveNotifications.Source(krakow, dry, t("12:34")))
        LiveNotifications.LiveRain.refresh(context)
        rang(1)
        assertEquals(texts(phone.shade.values), phone.rang, phone.shade.values.toList())
    }

    @Test
    fun `every redraw announces what it finds, except when the user switches the place`() {
        val src = java.io.File("src/main/java/dev/pi0trdotsys/homebrewweather/widget")
        val silent = src.listFiles()!!.filter { it.extension == "kt" }
            .flatMap { f -> f.readLines().filter { "announce = false" in it }.map { "${f.name}: ${it.trim()}" } }
        // A redraw that kept silent also marked the storm it had found as announced, and nobody ever heard of it.
        assertEquals(silent.toString(), 1, silent.size)
        val provider = java.io.File(src, "WeatherWidgetProvider.kt").readText()
        assertTrue("announce = false" in provider.substringAfter("ACTION_NEXT_PLACE -> {").substringBefore("ACTION_BLINK_TICK ->"))
    }

    @Test
    fun `once-a-day alerts are once a day for the place, not for the widget`() {
        live("07:05", "09:30", widgets = mapOf(1 to kielce, 2 to kielce, 3 to here), every = 30)
        assertEquals(texts(phone.rang), 1, phone.rang.count { it.channelId == "morning_brief" })
        rang(1)
    }

    @Test
    fun `a brief for each of two towns`() {
        live("07:05", "09:30", widgets = mapOf(1 to kielce, 2 to krakow), every = 30)
        rang(2)
    }

    // ---- several sources about one rain ---------------------------------------------------------

    @Test
    fun `the radar and the forecast about the same rain ring once`() {
        context.set("settings:notif-radar-enabled", true)
        rain("13:00" to "14:15")
        phone.time = t("11:40")
        while (phone.time < t("15:00")) {
            radar(minutesAway = (t("12:50") - phone.time) / 60_000L)
            refresh(1, kielce)
            atMostOneEntry()
            phone.time += 5 * 60_000L
        }
        rang(1)
    }

    @Test
    fun `rain on the way to work rings once, with the trip in it`() {
        trip(13)
        rain("13:00" to "14:30")
        live("11:20", "15:30") { atMostOneEntry() }
        rang(1)
        assertTrue(texts(phone.rang), "w drodze, 13-15" in phone.rang.single().let { it.title + it.text })
    }

    @Test
    fun `the trip is still in the entry when the countdown takes over`() {
        trip(13)
        rain("13:00" to "14:30")
        live("11:20", "12:45")
        val entry = phone.shade.values.single()
        assertTrue(texts(phone.shade.values), "13" in entry.text && "drodze" in entry.text)
    }

    @Test
    fun `both trips of a rainy day are announced`() {
        trip(12)
        context.set("settings:commute-back-enabled", true)
        context.set("settings:commute-back-hour", 17)
        rain("11:30" to "19:30")
        live("10:05", "18:55") { atMostOneEntry() }
        assertEquals(texts(phone.rang), 2, phone.rang.count { "drodze" in it.title + it.text })
    }

    // ---- storms: nothing lost, nothing late, nothing twice --------------------------------------

    private fun storm(from: String, to: String, code: Int = 95) {
        rain(from to to, mm = 2.0)
        sky.code = { if (between(from, to)(it)) code else 3 }
    }

    private fun official(id: String, event: String, from: String, to: String, degree: Int = 1, text: String = "Prognozowane jest zjawisko.") =
        WeatherApi.OfficialWarning(id, event, degree, "2026-11-18T$from", "2026-11-18T$to", text)

    @Test
    fun `a storm is announced on the refresh that sees it, once`() {
        storm("15:00", "16:00")
        live("10:00", "10:01")
        rang(1)
        assertEquals("Ostrzeżenie: burza", phone.rang.single().title)
        live("10:10", "17:30") { assertTrue(texts(phone.shade.values), warnings().size == 1) }
        rang(1)
    }

    @Test
    fun `an official warning still rings, and takes the place of the one read off the forecast`() {
        storm("15:00", "16:00")
        live("10:00", "12:00")
        sky.official = listOf(official("Sk1", "Burze", "14:00", "19:00"))
        live("12:00", "12:01")
        assertEquals("the first refresh with it says it:\n${texts(phone.rang)}", "Ostrzeżenie IMGW, 1. stopnia: burze", phone.rang.last().title)
        live("12:10", "18:00") { assertEquals(texts(phone.shade.values), listOf("Ostrzeżenie IMGW, 1. stopnia: burze"), warnings().map { it.title }) }
        rang(2)
    }

    @Test
    fun `with an official warning out the forecast does not repeat it, hail or not`() {
        sky.official = listOf(official("Sk1", "Burze z gradem", "14:00", "19:00"))
        storm("15:00", "16:00")
        live("10:00", "18:00") { assertEquals(texts(phone.shade.values), 1, warnings().size) }
        rang(1)
    }

    @Test
    fun `an official warning from the morning does not hide the storm that comes in the evening`() {
        sky.official = listOf(official("Sk1", "Burze z gradem", "13:00", "23:00"))
        storm("20:00", "21:00")
        live("10:10", "13:50")
        rang(1)
        live("13:50", "21:30")
        assertEquals(listOf("Ostrzeżenie IMGW, 1. stopnia: burze z gradem", "Ostrzeżenie: burza"), phone.rang.map { it.title })
    }

    @Test
    fun `an official warning for the evening does not hide a storm at noon`() {
        sky.official = listOf(official("Sk1", "Burze", "20:00", "23:00"))
        storm("12:00", "13:00")
        live("10:00", "11:00")
        assertEquals(texts(phone.rang), setOf("Ostrzeżenie: burza", "Ostrzeżenie IMGW, 1. stopnia: burze"), phone.rang.map { it.title }.toSet())
    }

    @Test
    fun `every official warning is announced, however many there are`() {
        sky.official = listOf("Burze", "Silny wiatr", "Intensywne opady deszczu", "Gęsta mgła", "Oblodzenie")
            .mapIndexed { i, event -> official("Sk$i", event, "14:00", "19:00") }
        live("10:10", "11:00")
        rang(5)
        assertEquals("none has taken the place of another:\n${texts(phone.shade.values)}", 5, phone.shade.size)
    }

    @Test
    fun `a forecast that wavers between storm and hail says each once, the worse one last`() {
        storm("15:00", "16:00")
        phone.time = t("10:00")
        var hail = false
        while (phone.time < t("14:00")) {
            storm("15:00", "16:00", code = if (hail) 96 else 95)
            refresh(1, kielce)
            hail = !hail
            phone.time += 30 * 60_000L
        }
        assertEquals(listOf("Ostrzeżenie: burza", "Ostrzeżenie: burza z gradem"), phone.rang.map { it.title })
        assertEquals(texts(phone.shade.values), listOf("Ostrzeżenie: burza z gradem"), warnings().map { it.title })
    }

    @Test
    fun `a storm that one forecast leaves out is not announced again, a second storm is`() {
        storm("14:00", "15:00")
        live("10:00", "10:30")
        sky.code = { 3 }
        live("10:30", "11:00")
        storm("14:00", "15:00")
        live("11:00", "15:30")
        rang(1)
        storm("19:00", "20:00")
        live("15:30", "18:00")
        rang(2)
    }

    @Test
    fun `a storm that passes sooner than expected does not hide the next one`() {
        storm("14:00", "20:00")
        live("10:00", "14:40")
        rang(1)
        sky.code = { if (it < t("15:00")) 95 else 3 }
        sky.mm = { if (it in t("14:00") until t("15:00")) 2.0 else 0.0 }
        live("14:40", "17:00")
        storm("19:00", "20:00")
        live("17:00", "17:01")
        rang(2)
        assertEquals("Ostrzeżenie: burza", phone.rang.last().title)
    }

    @Test
    fun `a second storm, in sight all along, is announced before it comes`() {
        val storms = listOf(between("14:00", "15:00"), between("18:00", "19:00"))
        sky.code = { time -> if (storms.any { it(time) }) 95 else 3 }
        sky.mm = { time -> if (storms.any { it(time) }) 2.0 else 0.0 }
        live("10:00", "17:20")
        rang(1)
        live("17:20", "18:00")
        rang(2)
        assertTrue(texts(phone.rang), "urza za ok." in phone.rang.last().let { it.title + it.text })
    }

    @Test
    fun `the rain of a storm that has been announced does not ring after a pause`() {
        storm("14:00", "15:00")
        val stormy = sky.mm
        sky.mm = { if (between("15:45", "16:30")(it)) 0.5 else stormy(it) }
        live("10:00", "17:00")
        rang(1)
    }

    @Test
    fun `a storm at the time of the trip stays in the shade next to nothing about the same storm`() {
        trip(15)
        storm("15:00", "17:00")
        live("11:00", "16:30") { assertEquals(texts(phone.shade.values), "Ostrzeżenie: burza", warnings().single().title) }
    }

    @Test
    fun `a rain alert on the way to work does not push the storm warning out`() {
        trip(13)
        storm("16:00", "17:00")
        val stormy = sky.mm
        sky.mm = { if (between("12:50", "14:40")(it)) 0.5 else stormy(it) }
        live("11:00", "15:00") { assertEquals(texts(phone.shade.values), "Ostrzeżenie: burza", warnings().single().title) }
        assertTrue("the trip is announced too:\n${texts(phone.rang)}", phone.rang.any { "drodze" in it.title + it.text })
    }

    @Test
    fun `a warning the system does not show is not taken for said`() {
        phone.blocked += "severe_alerts"
        trip(15)
        storm("15:00", "16:00")
        live("11:00", "15:30")
        assertTrue("the storm is on the way to work, and that still rings:\n${texts(phone.rang)}", phone.rang.any { "Burza w drodze" in it.title + it.text })
    }

    // ---- strong wind ----------------------------------------------------------------------------

    @Test
    fun `strong wind is one alert, not a warning and a threshold`() {
        context.set("settings:brief-enabled", false)
        sky.gust = { if (between("14:00", "19:00")(it)) 82.0 else 20.0 }
        live("10:00", "18:00", widgets = mapOf(1 to kielce, 2 to here), every = 30) { atMostOneEntry() }
        rang(1)
        assertEquals("Ostrzeżenie: silny wiatr", phone.rang.single().title)
    }

    @Test
    fun `strong wind announced the evening before is not announced again as a threshold`() {
        context.set("settings:brief-enabled", false)
        val windy = at(warsaw, "2026-11-19T11:00")..at(warsaw, "2026-11-19T17:00")
        sky.gust = { if (it in windy) 66.0 else 20.0 }
        live("20:00", "23:30", every = 30)
        phone.time = at(warsaw, "2026-11-19T06:00")
        while (phone.time < at(warsaw, "2026-11-19T15:00")) { refresh(1, kielce); phone.time += 30 * 60_000L }
        rang(1)
    }

    @Test
    fun `a storm with gusts is one warning that names both`() {
        storm("15:00", "17:00")
        sky.gust = { if (between("15:00", "17:00")(it)) 90.0 else 20.0 }
        live("10:00", "16:30") { assertEquals(texts(phone.shade.values), 1, warnings().size) }
        rang(1)
        assertTrue(phone.rang.single().text, "burza" in phone.rang.single().text && "orywy do 90 km/h" in phone.rang.single().text)
    }

    // ---- settings and the user's own hand -------------------------------------------------------

    @Test
    fun `without the countdown card the rain alert is a notification of its own`() {
        context.set("settings:live-rain-enabled", false)
        rain("13:00" to "14:15")
        live("11:30", "15:30") { atMostOneEntry() }
        rang(1)
        assertTrue(phone.rang.single().id != LiveNotifications.ID_LIVE_RAIN)
    }

    @Test
    fun `with rain alerts off the card stays silent`() {
        context.set("settings:notif-rain-enabled", false)
        rain("13:00" to "14:15")
        var seen = 0
        live("11:30", "15:30") { seen = maxOf(seen, phone.shade.size) }
        rang(0)
        assertEquals(1, seen)
    }

    @Test
    fun `with the rain channel blocked in the system the card goes on in its own`() {
        phone.blocked += "rain_alerts"
        rain("13:00" to "14:15")
        live("11:30", "13:30")
        assertEquals("live_rain", phone.shade.values.single().channelId)
    }

    @Test
    fun `of two rainy towns each has its alert, and neither takes the other's`() {
        rain("13:00" to "14:15")
        val later = Weather(warsaw).apply { mm = { if (between("13:20", "15:00")(it)) 0.5 else 0.0 } }
        phone.time = t("11:30") + 20_000L
        while (phone.time < t("14:10")) {
            refresh(1, kielce)
            refresh(2, krakow, later.forecast(phone.time))
            listOf("Kielce", "Kraków").forEach { town ->
                assertTrue("$town twice:\n${texts(phone.shade.values)}", phone.shade.values.count { town in it.title + it.text } <= 1)
            }
            if (phone.time > t("13:00")) assertEquals(texts(phone.shade.values), 2, phone.shade.size)
            phone.time += 10 * 60_000L
        }
        rang(2)
    }

    @Test
    fun `the card swiped away does not come back for the same rain`() {
        rain("13:00" to "14:15")
        live("11:30", "12:40")
        swipeTheCard()
        live("12:40", "14:10") { assertTrue("back again:\n${texts(phone.shade.values)}", phone.shade.isEmpty()) }
        rang(1)
        rain("17:00" to "18:00")
        live("16:10", "17:00")
        rang(2)
    }

    @Test
    fun `the silent card swiped away early still leaves the alert`() {
        rain("13:00" to "14:15")
        live("11:30", "12:15")
        swipeTheCard()
        live("12:15", "14:10") { atMostOneEntry() }
        rang(1)
    }

    @Test
    fun `looking at another town on one widget does not silence its alert on another`() {
        rain("13:00" to "14:15")
        phone.time = t("12:35")
        WeatherNotifier.primeState(context, 1, krakow, sky.forecast(phone.time))
        refresh(2, krakow)
        rang(1)
    }

    @Test
    fun `the brief leaves out rain that has just rung, and keeps rain that is still to come`() {
        rain("07:00" to "08:30")
        live("06:20", "07:15")
        val brief = phone.rang.single { it.channelId == "morning_brief" }
        assertFalse("${brief.text} / ${brief.expanded}", "pada" in (brief.expanded ?: brief.text) || "deszcz od" in (brief.expanded ?: brief.text))
        assertTrue("the day still has its weather: ${brief.text}", "deszcz" in brief.text)

        setUp()
        val other = MemoryContext().also { it.set("settings:lang", "pl"); it.set("settings:tone", "clean") }
        rain("15:00" to "18:00")
        phone.time = t("07:05")
        WeatherNotifier.evaluate(other, 1, kielce, sky.forecast(phone.time))
        assertTrue(phone.rang.single().text, "deszcz od 15:00" in phone.rang.single().text)
    }

    @Test
    fun `an update of the app announces nothing a second time`() {
        rain("13:00" to "17:00")
        storm("15:00", "16:00")
        val stormy = sky.mm
        sky.mm = { if (between("13:00", "17:00")(it)) 0.5 else stormy(it) }
        live("10:00", "13:40")
        val before = phone.rang.size
        forgetWhatWasSaid()
        live("13:40", "15:00")
        assertEquals(texts(phone.rang), before, phone.rang.size)
    }

    // ---- helpers --------------------------------------------------------------------------------

    private fun trip(hour: Int) {
        context.set("settings:commute-enabled", true)
        context.set("settings:commute-hour", hour)
        context.set("settings:commute-hours", 2)
    }

    private fun swipeTheCard() {
        assertTrue(LiveNotifications.ID_LIVE_RAIN in phone.shade)
        val card = phone.shade.remove(LiveNotifications.ID_LIVE_RAIN)!!
        card.card!!.let { LiveNotifications.LiveRain.dismissed(context, it.city, it.from, it.to) }
    }

    /** The memory an older version of the app did not keep. */
    private fun forgetWhatWasSaid() = NotifStatePrefs.setSaid(context, "")

    /** Two radar pictures twenty minutes apart: a front that reaches the middle in [minutesAway], five minutes a cell. */
    private fun radar(minutesAway: Long) {
        fun picture(minutes: Long): IntArray {
            val g = RadarBackdrop.GRID
            val front = g / 2 - 1 - (minutes / 5).toInt()
            return IntArray(g * g) { i -> if (i % g <= front && i % g > front - 6) 1 else 0 }
        }
        context.getSharedPreferences("radar_prefs", 0).edit()
            .putString("m_50.9_20.6", RadarBackdrop.encode(RadarBackdrop.Map(picture(minutesAway), phone.time - 60_000L)))
            .putString("p_50.9_20.6", RadarBackdrop.encode(RadarBackdrop.Map(picture(minutesAway + 20), phone.time - 21 * 60_000L)))
            .apply()
    }
}
