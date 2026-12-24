package dev.pi0trdotsys.homebrewweather.widget

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The hero's sentence must never lose its end: "pada, koniec za ok. 25 min" was drawn as "pada, koniec za o…" with the room
 * under the weather icon empty. These tests lay the sentence out for every footprint, language and system font size and
 * compare its width with the room it is given.
 */
class HeroLineTest {

    /** What the main widget draws, and the room (dp) the layout gives it. */
    private class Drawn(val text: String, val textDp: Float, val roomDp: Float, val ownRow: Boolean) {
        val widthDp get() = text.length * CELL * textDp
        val fits get() = widthDp <= roomDp + 0.01f
        override fun toString() = "'$text' needs ${"%.0f".format(widthDp)} of ${"%.0f".format(roomDp)}dp at ${"%.1f".format(textDp)}dp"
    }

    private fun drawn(content: WidgetContent, w: Int, h: Int, fontScale: Float = 1f): Drawn? =
        drawn(WidgetMetrics.forSize(w, h, content.rows(), fontScale))

    private fun drawn(m: WidgetMetrics): Drawn? {
        if (!m.showNowLine) return null
        val inner = m.widthDp - 2f * m.padDp
        // weather_widget.xml: icon, 6dp, then the sentence's column; 6:5 with the stat column when there is one
        val beside = (inner - m.heroIconDp - 6f) * if (m.showStats) 6f / 11f else 1f
        return Drawn(m.heroLine.text, m.heroLine.textDp, if (m.heroLine.ownRow) inner else beside, m.heroLine.ownRow)
    }

    @Test
    fun `the sentence is whole at every size, in both languages, with any system font`() {
        val cut = mutableListOf<String>()
        everyContent { name, content ->
            for (w in 180..420 step 10) for (h in 90..260 step 10) {
                if (CompactArt.isWide(w, h)) continue
                for (font in FONT_SCALES) {
                    val d = drawn(content, w, h, font) ?: continue
                    if (!d.fits || d.text !in content.heroLines) cut += "$name ${w}x$h, font $font: $d"
                }
            }
        }
        assertTrue("${cut.size} cut, e.g.\n${cut.take(12).joinToString("\n")}", cut.isEmpty())
    }

    @Test
    fun `when it does not fit beside the icon, it takes the row under it and stays complete`() {
        // the size a real phone gives a 4x2, with the air quality on the right
        val content = content(raining(endsIn = 25), PlTexts, aqi = 62)
        assertEquals("pada, koniec za ok. 25 min", content.heroLine)
        for (font in FONT_SCALES) {
            val d = drawn(content, 368, 176, font)!!
            assertEquals("font $font", content.heroLine, d.text)
            assertTrue("font $font: $d", d.fits)
            assertTrue("font $font: $d is too small to read", d.textDp >= 9f)
        }
        for ((w, h, font) in listOf(Triple(368, 176, 1.5f), Triple(368, 220, 1f), Triple(300, 176, 1f), Triple(250, 110, 1f))) {
            assertTrue("${w}x$h, font $font", drawn(content, w, h, font)!!.ownRow)
        }
    }

    @Test
    fun `a sentence that fits beside the icon stays there`() {
        for (line in listOf(content(dry(), PlTexts, aqi = 62), content(rainIn(25), PlTexts, aqi = 20))) {
            assertFalse(line.heroLine, drawn(line, 368, 176)!!.ownRow)
        }
    }

    @Test
    fun `with no room even for the whole row it says less, in whole words`() {
        val pl = content(raining(endsIn = 25), PlTexts)
        assertEquals(listOf("pada, koniec za ok. 25 min", "pada jeszcze ~25 min", "pada"), pl.heroLines)
        val en = content(raining(endsIn = 25), EnTexts)
        assertEquals(listOf("raining, ends in about 25 min", "rain ends in ~25 min", "raining"), en.heroLines)

        fun fit(room: Float) = HeroLine.fit(pl.heroLines, naturalDp = 12f, besideDp = room * 0.5f, rowDp = room).text
        assertEquals("pada, koniec za ok. 25 min", fit(200f))
        assertEquals("pada jeszcze ~25 min", fit(120f))
        assertEquals("pada", fit(60f))
        assertEquals("pada", fit(12f))
    }

    @Test
    fun `rain still to come never shrinks to a word that says it is raining`() {
        for (texts in listOf(PlTexts, EnTexts)) {
            val ongoing = RainWindow.Kind.entries.map { texts.rainOngoing(it) }
            val near = content(rainIn(25), texts).heroLines
            val soon = RainWindow.wordings(RainWindow.Window(RainWindow.Kind.RAIN, 0, "11:00", "23:00", ongoing = false), texts)
            for (line in near + soon) {
                assertFalse(line, ongoing.any { line.startsWith(it) })
                assertFalse("just '$line' does not say when", line in listOf("deszcz", "rain"))
            }
        }
        assertEquals(listOf("deszcz za ok. 25 min", "deszcz za ~25 min", "deszcz wkrótce"), content(rainIn(25), PlTexts).heroLines)
    }

    @Test
    fun `the minute tick changes the sentence and moves nothing`() {
        // Between two refreshes the tick alone keeps the sentence true: "deszcz za ok. 10 min" becomes the longer "pada,
        // koniec za ok. 40 min" when the rain starts. The other rows keep the size of the last full render.
        val cut = mutableListOf<String>()
        for (texts in listOf(PlTexts, EnTexts)) for (before in SENTENCES) for (after in SENTENCES) {
            for (aqi in listOf(20, 62)) for (stale in listOf(false, true)) for (font in listOf(1f, 1.5f)) {
                for ((w, h) in listOf(368 to 176, 368 to 220, 300 to 176, 250 to 110, 220 to 150, 180 to 110, 170 to 170)) {
                    val shown = content(before, texts, aqi, stale = stale).rows()
                    val full = WidgetMetrics.forSize(w, h, shown, font)
                    // the tick does not know whether the forecast on screen is stale, which adds a line to the stat column
                    val now = content(after, texts, aqi).rows().inLayout(shown.layout(full.heroLine.ownRow))
                    val tick = WidgetMetrics.forSize(w, h, now, font)
                    assertEquals("${w}x$h, font $font", full.copy(heroLine = tick.heroLine), tick)
                    assertEquals(full.heroLine.ownRow, tick.heroLine.ownRow)
                    val d = drawn(tick) ?: continue
                    if (!d.fits || d.text !in now.heroLines) cut += "${texts.lang} ${w}x$h, font $font: $d"
                }
            }
        }
        assertTrue("${cut.size} cut, e.g.\n${cut.take(12).joinToString("\n")}", cut.isEmpty())
    }

    @Test
    fun `nothing writes the sentence without its size`() {
        // The tick used to change the text alone, so the sentence kept the size made for a shorter one and lost its end.
        val provider = File("src/main/java/dev/pi0trdotsys/homebrewweather/widget/WeatherWidgetProvider.kt").readText()
        assertEquals(0, Regex("""setTextViewText\(R\.id\.widget_now_(line|row)""").findAll(provider).count())
        assertEquals("full render, no-data screen and tick", 3, Regex("""(?<!fun )setHeroLine\(rv""").findAll(provider).count())
        val tick = provider.substringAfter("internal fun tickViews(").substringBefore("\n        }\n")
        assertTrue("the tick keeps the layout on screen", tick.contains("inLayout(") && tick.contains("setHeroLine(rv"))
    }

    @Test
    fun `its own row starts at the widget's left edge and spans it`() {
        val layout = File("src/main/res/layout/weather_widget.xml").readText()
        val hero = layout.indexOf("@+id/widget_hero_row")
        val row = layout.indexOf("@+id/widget_now_row")
        val rule = layout.indexOf("@+id/widget_rule")
        assertTrue("under the hero row, above the rule", row in (hero + 1) until rule)
        // one level inside widget_content: not in the hero row, whose first column is the icon
        val opening = layout.lastIndexOf("<TextView", row)
        assertEquals("a direct child of widget_content", 8, opening - layout.lastIndexOf('\n', opening) - 1)
        assertTrue(layout.substring(opening, layout.indexOf("/>", opening)).contains("""android:layout_width="match_parent""""))
    }

    @Test
    fun `an empty stat column takes no room from the sentence`() {
        // Between 205 and 235dp there is no room for the air quality, so nothing may be kept for it.
        val m = WidgetMetrics.forSize(220, 150, content(raining(endsIn = 25), PlTexts, aqi = 62).rows(), 1f)
        assertFalse(m.showAqi)
        assertFalse(m.showStats)
    }

    @Test
    fun `a larger system font makes the text larger and costs no row`() {
        for ((w, h) in listOf(368 to 176, 300 to 176, 250 to 110, 180 to 110, 180 to 90, 170 to 170)) {
            val rows = content(raining(endsIn = 25), PlTexts, aqi = 62).rows()
            val normal = WidgetMetrics.forSize(w, h, rows)
            var last = normal.footerTextDp
            for (font in listOf(1.15f, 1.3f, 1.5f, 1.8f, 2f)) {
                val m = WidgetMetrics.forSize(w, h, rows, font)
                assertEquals("${w}x$h, font $font", normal.tier, m.tier)
                assertTrue("${w}x$h, font $font: ${m.footerTextDp}dp after ${last}dp", m.footerTextDp >= last - 0.2f)
                last = m.footerTextDp
            }
        }
        val rows = content(raining(endsIn = 25), PlTexts, aqi = 62).rows()
        assertTrue(WidgetMetrics.forSize(368, 176, rows, 1.5f).footerTextDp > WidgetMetrics.forSize(368, 176, rows).footerTextDp * 1.2f)
    }

    @Test
    fun `nothing leaves the widget when the system font is large`() {
        val tall = mutableListOf<String>()
        everyContent { name, content ->
            for (w in 180..420 step 20) for (h in 90..260 step 10) {
                if (CompactArt.isWide(w, h)) continue
                for (font in FONT_SCALES) {
                    val m = WidgetMetrics.forSize(w, h, content.rows(), font)
                    val need = heightOf(m)
                    // a dp is the rounding of icons and padding to whole dp
                    if (need > h + 1f) tall += "$name ${w}x$h, font $font: needs ${"%.1f".format(need)}dp"
                }
            }
        }
        assertTrue("${tall.size} too tall, e.g.\n${tall.take(12).joinToString("\n")}", tall.isEmpty())
    }

    @Test
    fun `the strip and the wide layout never cut the sentence either`() {
        val cut = mutableListOf<String>()
        for (texts in listOf(PlTexts, EnTexts)) for (temp in listOf(-12.0, 4.0, 18.0)) for (weather in SENTENCES) {
            val content = content(weather, texts)
            for (density in listOf(2f, 2.625f, 2.75f, 3f, 3.5f)) {
                for (w in 180..420 step 10) for (h in listOf(56, 72, 80, 96)) {
                    val s = CompactArt.layoutStrip((w * density).toInt(), (h * density).toInt(), CompactArt.temperatureText(temp), wantCurve = true, wantMetaRow = true)
                    val (line, scale) = CompactArt.fitLine(content.heroLines, s.text.w, s.rowScale)
                    if (!whole(line, content) || PixelFont.widthUnits(line) * scale > s.text.w) cut += "strip ${w}x$h @$density $temp: '$line'"
                }
                for (w in 400..700 step 10) for (h in listOf(80, 96, 110, 130)) {
                    if (!CompactArt.isWide(w, h)) continue
                    val s = CompactArt.layoutWide((w * density).toInt(), (h * density).toInt(), CompactArt.temperatureText(temp), wantMetaRow = true, wantCurve = true, wantFooter = h >= 100).strip
                    val (line, scale) = CompactArt.fitLine(content.heroLines, s.text.w, s.rowScale)
                    if (!whole(line, content) || PixelFont.widthUnits(line) * scale > s.text.w) cut += "wide ${w}x$h @$density $temp: '$line'"
                }
            }
        }
        assertTrue("${cut.size} cut, e.g.\n${cut.take(12).joinToString("\n")}", cut.isEmpty())
    }

    // ---------------------------------------------------------------- the made-up weather

    private fun whole(line: String, content: WidgetContent) = content.heroLines.any { PixelFont.sanitize(it).trim() == line }

    /** Every kind of sentence the hero can say, in both languages, with and without the columns beside it. */
    private fun everyContent(check: (String, WidgetContent) -> Unit) {
        for (texts in listOf(PlTexts, EnTexts)) for (weather in SENTENCES) for (density in WidgetDensity.entries) {
            for (aqi in listOf(20, 142)) for (stale in listOf(false, true)) {
                val content = content(weather, texts, aqi, density, stale)
                check("${texts.lang} $density aqi $aqi${if (stale) " stale" else ""}", content)
            }
        }
    }

    private fun content(
        weather: WeatherApi.WeatherData, texts: Texts, aqi: Int = 20,
        density: WidgetDensity = WidgetDensity.STANDARD, stale: Boolean = false,
    ) = WidgetContent.build(weather.copy(usAqi = aqi), density, offline = false, texts = texts, nowMillis = NOW, stale = stale)

    /** Height (dp) of the rows [m] draws, from the line factors in WidgetMetrics' reference design. */
    private fun heightOf(m: WidgetMetrics): Float {
        val line = 1.17f
        val stats = (if (m.showBars) m.sparkTextDp * 1.25f else 0f) +
            (if (m.showAqi) m.statTextDp * 1.25f else 0f) + (if (m.showSync) m.statTextDp * 1.25f else 0f)
        val temp = 33f * m.scale
        val sentence = if (m.showNowLine) m.heroLine.textDp * line else 0f
        val hero = if (m.heroLine.ownRow) maxOf(temp, m.heroIconDp.toFloat(), stats) + sentence
        else maxOf(temp + sentence, m.heroIconDp.toFloat(), stats)
        var h = 2f * m.padDp + m.headerTextDp * 1.34f + 3f + hero + 9f
        h += (if (m.showDayLabel) m.dayLabelTextDp * line else 0f) + m.dayIconDp + 4f + m.dayTempTextDp * line
        if (m.showPop) h += m.popRowDp
        if (m.showCurve) h += m.curveHeightDp + 4f
        if (m.showMeta) h += m.metaRowDp + 4f
        if (m.showFooter) h += m.footerTextDp * line + 3f
        return h
    }

    companion object {
        /** One character of the monospace font, as a fraction of its size. */
        private const val CELL = 0.6f

        private val FONT_SCALES = listOf(0.85f, 1f, 1.15f, 1.3f, 1.5f, 1.8f, 2f)

        /** Five past noon, UTC, on an ordinary day. The forecasts start at noon and are for a place at UTC. */
        private const val PAST_NOON = 5
        private const val NOW = ORDINARY_DAY_MS + PAST_NOON * 60_000L

        private fun iso(minutesFromNoon: Int): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(ORDINARY_DAY_MS + minutesFromNoon * 60_000L))

        private fun forecast(code: Int, popNow: List<Int>, nowcast: List<Double>) = WeatherApi.WeatherData(
            isDay = true, currentWeatherCode = code, currentTemperature = 4.0, apparentTemperature = 1.0, humidityPercent = 80,
            windSpeedKmh = 10.0, currentPrecipitationProbability = popNow.first(), usAqi = 20, utcOffsetSeconds = 0,
            daily = (0 until 5).map { WeatherApi.DailyEntry(iso(it * 24 * 60).take(10), 61, 8.0, -3.0, 80) },
            hourly = (0 until 30).map { WeatherApi.HourlyEntry(iso(it * 60), popNow.getOrElse(it) { 0 }, if (popNow.getOrElse(it) { 0 } >= 50) 61 else 3, 4.0) },
            nowcast = nowcast.mapIndexed { i, mm -> RainNowcast.Step(iso(i * 15), mm) },
        )

        private fun dry() = forecast(3, listOf(10), emptyList())

        /** Raining now, dry again [endsIn] minutes from now (10, 25, 40...: the forecast is in quarters of an hour). */
        private fun raining(endsIn: Int) = forecast(61, listOf(90, 20), List(12) { if (it * 15 < endsIn + PAST_NOON) 0.6 else 0.0 })

        /** Dry now, rain [minutes] from now. */
        private fun rainIn(minutes: Int) = forecast(3, listOf(40, 80, 80), List(12) { if (it * 15 >= minutes + PAST_NOON) 0.6 else 0.0 })

        /** Every sentence there is: by the minute, by the hour, and a plain sky. */
        private val SENTENCES = listOf(
            dry(),
            raining(endsIn = 25),
            raining(endsIn = 85),
            rainIn(25),
            forecast(61, listOf(90, 90, 90, 90), emptyList()),
            forecast(61, List(30) { 90 }, emptyList()),
            forecast(3, listOf(80, 80, 80, 80, 10), emptyList()),
            forecast(3, listOf(10, 10, 80, 80, 10), emptyList()),
            forecast(73, listOf(90, 90, 90, 10), emptyList()),
            forecast(95, listOf(90, 90, 90, 10), emptyList()),
        )
    }
}
