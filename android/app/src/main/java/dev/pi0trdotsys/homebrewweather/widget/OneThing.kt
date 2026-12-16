package dev.pi0trdotsys.homebrewweather.widget

/**
 * "Today, one thing": the single most useful sentence about the day, for the strip widget that says one thing in big type
 * instead of a row of numbers. Chosen by what matters most: an official warning in force, then rain by the minute or an
 * ongoing downpour, then the hour to take an umbrella, then a day of real heat or frost, and only then the plain sky.
 *
 * Pure: everything it needs is in [weather], [texts] and the clock.
 */
object OneThing {

    enum class Kind { WARNING, RAIN, UMBRELLA, EXTREME, PLAIN }

    data class Pick(val kind: Kind, val text: String)

    const val HEAT_FROM_C = 30
    const val FROST_BELOW_C = -10

    /** An umbrella is worth a sentence when the rain starts within this many hours, and not before the next one. */
    const val UMBRELLA_WITHIN_HOURS = 10

    fun pick(weather: WeatherApi.WeatherData, texts: Texts, nowMillis: Long): Pick {
        val localNow = WeatherApi.localMinuteIso(nowMillis, weather.utcOffsetSeconds ?: 3600)

        // 1. a warning in force right now, the most severe
        weather.official
            .filter { it.from <= localNow && localNow <= it.to }
            .maxByOrNull { it.degree }
            ?.let { return Pick(Kind.WARNING, texts.officialTitle(it.event, it.degree)) }

        val window = RainWindow.today(weather.hourly, weather.currentWeatherCode)

        // 2. rain by the minute, or already falling
        WidgetContent.nowcastLine(weather, window?.kind ?: RainWindow.Kind.RAIN, texts, nowMillis)
            ?.let { return Pick(Kind.RAIN, it) }
        if (window != null && window.ongoing) return Pick(Kind.RAIN, RainWindow.short(window, texts))

        // 3. an umbrella later today
        if (window != null && window.startsInHours in 1..UMBRELLA_WITHIN_HOURS) {
            val hour = window.start.substringAfter('T').take(2).toIntOrNull()
            if (hour != null && window.kind != RainWindow.Kind.SNOW) return Pick(Kind.UMBRELLA, texts.umbrellaAt(hour))
            return Pick(Kind.RAIN, RainWindow.short(window, texts))
        }

        // 4. a day of real heat or frost
        val today = weather.daily.firstOrNull()
        today?.tempMax?.takeIf { !it.isNaN() && it >= HEAT_FROM_C }?.let { return Pick(Kind.EXTREME, texts.oneHot(Math.round(it).toInt())) }
        today?.tempMin?.takeIf { !it.isNaN() && it <= FROST_BELOW_C }?.let { return Pick(Kind.EXTREME, texts.oneFrost(Math.round(it).toInt())) }

        // 5. nothing to warn about: the sky
        val kind = Wmo.wmoToKind(weather.currentWeatherCode)
        val wear = Outfit.now(weather)?.let { texts.outfit(it) }
        return Pick(Kind.PLAIN, if (wear != null) "${texts.kindLabel(kind)}, $wear" else texts.kindLabel(kind))
    }
}

/**
 * Lays a sentence out in the pixel font in at most [MAX_LINES] lines, as large as fits a [widthPx] × [heightPx] box: words
 * are never split, and the scale is a whole number of pixels per font cell.
 */
object OneThingLayout {

    const val MAX_LINES = 2
    const val GAP_ROWS = 2

    data class Fit(val lines: List<String>, val scale: Int)

    fun fit(text: String, widthPx: Int, heightPx: Int, widthUnits: (String) -> Int = PixelFont::widthUnits, rows: Int = PixelFont.ROWS): Fit? {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty() || widthPx < 1 || heightPx < 1) return null
        var best: Fit? = null
        for (lineCount in 1..MAX_LINES) {
            val lines = wrap(words, lineCount, widthUnits) ?: continue
            val unitsW = lines.maxOf(widthUnits)
            val unitsH = lines.size * rows + (lines.size - 1) * GAP_ROWS
            val scale = minOf(widthPx / unitsW, heightPx / unitsH)
            if (scale >= 1 && (best == null || scale > best.scale)) best = Fit(lines, scale)
        }
        return best
    }

    /** Splits [words] into exactly [lineCount] (or fewer) lines, as evenly as the widest line allows; null if there are too few words. */
    private fun wrap(words: List<String>, lineCount: Int, widthUnits: (String) -> Int): List<String>? {
        if (lineCount == 1) return listOf(words.joinToString(" "))
        if (words.size < lineCount) return null
        var bestSplit: List<String>? = null
        var bestWidth = Int.MAX_VALUE
        for (cut in 1 until words.size) {
            val a = words.take(cut).joinToString(" ")
            val b = words.drop(cut).joinToString(" ")
            val w = maxOf(widthUnits(a), widthUnits(b))
            if (w < bestWidth) { bestWidth = w; bestSplit = listOf(a, b) }
        }
        return bestSplit
    }
}
