package dev.pi0trdotsys.homebrewweather.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import dev.pi0trdotsys.homebrewweather.MainActivity
import dev.pi0trdotsys.homebrewweather.R

/** The two small widgets that sit beside the main one (see [CompactWidgets]). */
enum class CompactKind(
    /** The widget picker's name for it. */
    val label: String,
    /** The footprint assumed until the host reports one (dp). */
    val defaultWidthDp: Int,
    val defaultHeightDp: Int,
) {
    /** 1x1: just the temperature, and one readout when something is going on. */
    TEMP("Temperature 1x1", 70, 70),

    /** 4x1: icon, temperature, the place and what the sky is doing, the next 24 hours. */
    STRIP("Strip 4x1", 280, 70),

    /** Not a widget of its own: the main widget when its footprint is wide and short (landscape). */
    WIDE("Wide", 640, 90),
}

/** The 1x1 temperature widget. */
class TempWidgetProvider : CompactWidgetProvider()

/** The 4x1 strip widget. */
class StripWidgetProvider : CompactWidgetProvider()

/**
 * Shared lifecycle of the small widgets. They have no buttons of their own: a tap opens the app
 * on their place, and long-press opens the host's usual "reconfigure" for the look.
 */
abstract class CompactWidgetProvider : android.appwidget.AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WeatherWidgetProvider.refreshWidget(context, appWidgetManager, it) }
        WeatherWorker.enqueuePeriodic(context)
    }

    override fun onEnabled(context: Context) {
        WeatherWorker.enqueuePeriodic(context)
    }

    override fun onDisabled(context: Context) {
        WeatherWidgetProvider.cancelWorkIfNoWidgets(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WidgetPrefs.removeCity(context, it) }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        WidgetSize.fromOptions(context, newOptions)?.let { size ->
            WidgetPrefs.setLastKnownMinWidthDp(context, appWidgetId, size.widthDp)
            WidgetPrefs.setLastKnownMinHeightDp(context, appWidgetId, size.heightDp)
        }
        WeatherWidgetProvider.refreshWidget(context, appWidgetManager, appWidgetId, announce = false)
    }
}

/**
 * Builds the small widgets: fetch like the main widget does (same cache, same alerts), then draw one
 * picture at the footprint the host granted. See [CompactArt] for the layout.
 */
object CompactWidgets {

    /** Which small widget [appWidgetId] is, or null for the main one (or an id the host doesn't know). */
    fun kindOf(context: Context, appWidgetId: Int): CompactKind? {
        val provider = try {
            AppWidgetManager.getInstance(context).getAppWidgetInfo(appWidgetId)?.provider
        } catch (e: Exception) {
            null
        } ?: return null
        return when (provider.className) {
            TempWidgetProvider::class.java.name -> CompactKind.TEMP
            StripWidgetProvider::class.java.name -> CompactKind.STRIP
            else -> null
        }
    }

    /**
     * Whether the *main* widget [appWidgetId] should be drawn in the wide layout now: its footprint is wide and short
     * (a 4x2 turned landscape), where the tall layout can only shrink its type and leave the width empty.
     */
    fun useWide(context: Context, appWidgetId: Int): Boolean {
        if (kindOf(context, appWidgetId) != null) return false
        val size = WidgetSize.resolve(context, appWidgetId)
        return CompactArt.isWide(size.widthDp, size.heightDp)
    }

    /** Components of the small widgets, for listing their ids. */
    fun components(context: Context): List<ComponentName> = listOf(
        ComponentName(context, TempWidgetProvider::class.java),
        ComponentName(context, StripWidgetProvider::class.java),
    )

    /**
     * The one readout the 1x1 can afford under its number: rain about to start (or falling now), else
     * the most pressing exception the main widget would put on its meta line. None on a quiet day.
     */
    fun tempReadouts(weather: WeatherApi.WeatherData, content: WidgetContent, nowMillis: Long): List<Readout> {
        val rain = RainNowcast.forWeather(weather, nowMillis)
        val start = rain?.startsInMinutes
        val first = when {
            rain != null && rain.ongoing -> Readout(MetaGlyph.DROP, "now", "raining", MetaTint.CYAN)
            start != null && start <= RAIN_READOUT_MAX_MIN -> {
                val minutes = RainNowcast.roundForSpeech(start)
                Readout(MetaGlyph.DROP, if (minutes == 0) "now" else "$minutes min", "rain in $minutes min", MetaTint.CYAN)
            }
            else -> null
        }
        return listOfNotNull(first) + content.metaReadouts
    }

    /** The smallest pixel-font scale a readout may be drawn at on the 1x1; below it the type is too small to read. */
    const val MIN_READOUT_SCALE = 2

    /** Rain this close is worth a line on a widget that otherwise says only the temperature. */
    const val RAIN_READOUT_MAX_MIN = 60

    fun build(context: Context, appWidgetId: Int, kind: CompactKind, announce: Boolean = true): RemoteViews {
        val texts = CapacitorStorage.lang(context).texts
        val rv = RemoteViews(context.packageName, R.layout.widget_compact)
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        val transparency = WidgetPrefs.getTransparency(context, appWidgetId)
        val theme = WidgetPrefs.getTheme(context, appWidgetId)
        var pal = WeatherWidgetProvider.paletteFor(context, appWidgetId, WidgetPrefs.getCachedWeather(context, appWidgetId)?.isDay)
        fun background() = rv.setInt(
            R.id.widget_root,
            "setBackgroundResource",
            if (pal.paper) transparency.paperDrawableRes else transparency.drawableRes,
        )
        background()

        val size = WidgetSize.resolve(context, appWidgetId).let {
            // An instance the host has not measured reads the main widget's default: use this kind's own.
            if (it.widthDp == WidgetPrefs.DEFAULT_MIN_WIDTH_DP && it.heightDp == WidgetPrefs.DEFAULT_MIN_HEIGHT_DP) {
                WidgetSize(kind.defaultWidthDp, kind.defaultHeightDp)
            } else {
                it
            }
        }
        val density = context.resources.displayMetrics.density
        val widthPx = Math.round(size.widthDp * density)
        val heightPx = Math.round(size.heightDp * density)

        val configure = Intent(context, WidgetConfigureActivity::class.java).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            data = Uri.parse("widgetconfig://widget/$appWidgetId")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val configurePending = PendingIntent.getActivity(context, appWidgetId * 10 + 1, configure, pendingFlags)

        val storedCity = WidgetPrefs.getCity(context, appWidgetId)
            ?: CapacitorStorage.lastAppCity(context)?.also { WidgetPrefs.setCity(context, appWidgetId, it) }
        if (storedCity == null) {
            rv.setOnClickPendingIntent(R.id.widget_root, configurePending)
            return placeholder(context, rv, kind, widthPx, heightPx, pal, texts.setCityHeader)
        }
        val city = WeatherWidgetProvider.resolveEffectiveCity(context, appWidgetId, storedCity)

        val openApp = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_CITY_LAT, city.lat)
            putExtra(MainActivity.EXTRA_CITY_LON, city.lon)
            putExtra(MainActivity.EXTRA_CITY_NAME, city.name)
            putExtra(MainActivity.EXTRA_CITY_LIVE, city.isLive)
        }
        rv.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, appWidgetId * 10, openApp, pendingFlags))

        // With more than one place, the right two fifths step to the next place (the main widget does it from its city name).
        val placeState = WidgetPrefs.getPlaceState(context, appWidgetId)
        if (placeState.canCycle) {
            val next = Intent(context, WeatherWidgetProvider::class.java).apply {
                action = WeatherWidgetProvider.ACTION_NEXT_PLACE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse("nextplace://widget/$appWidgetId")
            }
            rv.setOnClickPendingIntent(R.id.widget_next_zone, PendingIntent.getBroadcast(context, appWidgetId * 10 + 7, next, pendingFlags))
            rv.setViewVisibility(R.id.widget_next_zone, View.VISIBLE)
        } else {
            rv.setViewVisibility(R.id.widget_next_zone, View.GONE)
        }

        var isFresh = false
        var weather = if (WeatherWidgetProvider.debugForceOfflineCache) {
            WidgetPrefs.getCachedWeather(context, appWidgetId, city)
        } else {
            val cached = WidgetPrefs.getCachedWeather(context, appWidgetId, city)
            try {
                val fresh = WeatherRepository.fetch(context, city, cached)
                isFresh = true
                fresh
            } catch (e: Exception) {
                cached
            }
        }
        if (weather == null) {
            return placeholder(context, rv, kind, widthPx, heightPx, pal, city.name)
        }

        if (isFresh) {
            // Same alerts as the main widget: a small widget must not be a way to miss a storm warning.
            try {
                if (announce) WeatherNotifier.evaluate(context, appWidgetId, city, weather)
                else WeatherNotifier.primeState(context, appWidgetId, city, weather)
            } catch (e: Exception) {
                // best-effort, never break the widget
            }
            WidgetPrefs.setCachedWeather(context, appWidgetId, weather, city)
        }
        val now = System.currentTimeMillis()
        weather = weather.rebasedTo(now)
        pal = WeatherWidgetProvider.paletteFor(context, appWidgetId, weather.isDay)
        background()

        val online = WeatherWidgetProvider.isOnline(context)
        val dimmed = !online || !isFresh
        // The sentence under the number is the quiet one; the exceptions (a warning, wind, UV...) come from
        // the standard density, where the main widget would put them on its meta line.
        val pollen = CapacitorStorage.pollenEnabled(context)
        val extras = CapacitorStorage.extras(context)
        val quiet = WidgetContent.build(weather, WidgetDensity.MINIMAL, offline = !online, texts = texts, pollen = pollen, extras = extras)
        val content = quiet.copy(
            metaReadouts = WidgetContent.build(weather, WidgetDensity.STANDARD, offline = !online, texts = texts, pollen = pollen, extras = extras).metaReadouts,
        )
        val lookTheme = if (theme == WidgetTheme.AUTO_HEALTH) WeatherWidgetProvider.computeHealthTheme(weather) else theme
        val bitmap = when (kind) {
            CompactKind.TEMP -> drawTemp(context, widthPx, heightPx, weather, content, pal, dimmed, now)
            CompactKind.STRIP -> if (CapacitorStorage.oneThingStrip(context)) {
                drawOneThing(context, widthPx, heightPx, OneThing.pick(weather, texts, now), pal, dimmed)
            } else drawStrip(context, widthPx, heightPx, city.name, weather, content, pal, lookTheme, dimmed)
            CompactKind.WIDE -> drawWide(
                context, appWidgetId, widthPx, heightPx, city.name, weather, content,
                WidgetContent.build(weather, WidgetDensity.STANDARD, offline = !online, texts = texts, pollen = pollen, extras = extras),
                texts, pal, lookTheme, dimmed,
            )
        }
        rv.setImageViewBitmap(R.id.widget_compact_img, bitmap)
        rv.setContentDescription(
            R.id.widget_root,
            texts.a11ySummary(
                city.name,
                weather.currentTemperature.takeIf { !it.isNaN() }?.let { Math.round(it).toInt() },
                content.heroLine,
                content.metaLine?.takeIf { it.isNotBlank() },
            ),
        )
        return rv
    }

    /** What a small widget shows before it has a place or any weather: dashes, dim. */
    private fun placeholder(
        context: Context,
        rv: RemoteViews,
        kind: CompactKind,
        widthPx: Int,
        heightPx: Int,
        pal: Palette,
        description: String,
    ): RemoteViews {
        val bmp = Bitmap.createBitmap(max1(widthPx), max1(heightPx), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val text = CompactArt.temperatureText(Double.NaN)
        val color = HighContrast.dim(pal.large(TempColor.argb(Double.NaN)), pal.background)
        when (kind) {
            CompactKind.TEMP -> {
                val l = CompactArt.layoutTemp(widthPx, heightPx, text, hasReadout = false)
                PixelFont.draw(canvas, text, l.temperature.x, l.temperature.y, color, l.scale)
            }
            CompactKind.STRIP, CompactKind.WIDE -> {
                val l = CompactArt.layoutStrip(widthPx, heightPx, text, wantCurve = false, wantMetaRow = false)
                PixelFont.draw(canvas, text, l.temperature.x, l.temperature.y, color, l.tempScale)
            }
        }
        rv.setImageViewBitmap(R.id.widget_compact_img, WidgetGraphics.sized(context, bmp))
        rv.setContentDescription(R.id.widget_root, description)
        return rv
    }

    private fun max1(v: Int) = if (v < 1) 1 else v

    /** The 1x1: the temperature in its colour, and a readout under it when there is one. */
    fun drawTemp(
        context: Context,
        widthPx: Int,
        heightPx: Int,
        weather: WeatherApi.WeatherData,
        content: WidgetContent,
        pal: Palette,
        dimmed: Boolean,
        nowMillis: Long,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(max1(widthPx), max1(heightPx), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val text = CompactArt.temperatureText(weather.currentTemperature)
        // The first readout that can be drawn at a readable size in the band under the number; if none
        // can (they are all too long for a square), the number simply takes the whole footprint.
        val withBand = CompactArt.layoutTemp(widthPx, heightPx, text, hasReadout = true)
        val readout = withBand.readout?.let { box ->
            tempReadouts(weather, content, nowMillis).firstOrNull { r ->
                (MetaLineArt.layout(listOf(r), box.w, box.h)?.scale ?: 0) >= MIN_READOUT_SCALE
            }
        }
        val layout = if (readout != null) withBand else CompactArt.layoutTemp(widthPx, heightPx, text, hasReadout = false)
        val base = pal.large(TempColor.argb(weather.currentTemperature))
        PixelFont.draw(canvas, text, layout.temperature.x, layout.temperature.y, if (dimmed) HighContrast.dim(base, pal.background) else base, layout.scale)
        if (readout != null && layout.readout != null) {
            MetaLineArt.render(listOf(readout), layout.readout.w, layout.readout.h) { pal.meta(it) }?.let {
                CompactArt.drawCentred(canvas, it, layout.readout)
            }
        }
        return WidgetGraphics.sized(context, bmp)
    }

    /** The 4x1: icon, temperature, place and sky (and one readout), and the 24 hour curve if it fits. */
    /** The strip's "one thing" mode: the day's most useful sentence, as large as the box allows, coloured by what it is. */
    fun drawOneThing(context: Context, widthPx: Int, heightPx: Int, pick: OneThing.Pick, pal: Palette, dimmed: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(max1(widthPx), max1(heightPx), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val pad = maxOf(2, heightPx / 12)
        val fit = OneThingLayout.fit(pick.text, widthPx - 2 * pad, heightPx - 2 * pad) ?: return bmp
        val res = when (pick.kind) {
            OneThing.Kind.WARNING -> R.color.widget_crimson
            OneThing.Kind.RAIN, OneThing.Kind.UMBRELLA -> R.color.widget_cyan
            OneThing.Kind.EXTREME -> R.color.widget_amber
            OneThing.Kind.PLAIN -> R.color.widget_green
        }
        val color = pal.color(res).let { if (dimmed) HighContrast.dim(it, pal.background) else it }
        val lineH = PixelFont.ROWS * fit.scale
        val total = fit.lines.size * lineH + (fit.lines.size - 1) * OneThingLayout.GAP_ROWS * fit.scale
        var y = (heightPx - total) / 2
        for (line in fit.lines) {
            val x = (widthPx - PixelFont.widthUnits(line) * fit.scale) / 2
            PixelFont.draw(canvas, line, x, y, color, fit.scale)
            y += lineH + OneThingLayout.GAP_ROWS * fit.scale
        }
        return WidgetGraphics.sized(context, bmp)
    }

    fun drawStrip(
        context: Context,
        widthPx: Int,
        heightPx: Int,
        cityName: String,
        weather: WeatherApi.WeatherData,
        content: WidgetContent,
        pal: Palette,
        theme: WidgetTheme,
        dimmed: Boolean,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(max1(widthPx), max1(heightPx), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val text = CompactArt.temperatureText(weather.currentTemperature)
        val curveHours = weather.hourly.take(WidgetGraphics.CURVE_HOURS)
        val hasCurve = curveHours.count { !it.temperature.isNaN() } >= WidgetGraphics.CURVE_MIN_POINTS
        val readouts = content.metaReadouts
        val layout = CompactArt.layoutStrip(widthPx, heightPx, text, hasCurve, wantMetaRow = readouts.isNotEmpty())

        // Icon (a moon at night when the sky is clear, like the main widget).
        val kind = Wmo.wmoToKind(weather.currentWeatherCode)
        val iconKind = if (!weather.isDay && (kind == "sun" || kind == "partly")) "moon" else kind
        val icon = WidgetGraphics.icon(context, iconKind, layout.icon.w, BlinkPrefs.frame(context), pal.paper)
        canvas.drawBitmap(icon, layout.icon.x.toFloat(), layout.icon.y.toFloat(), null)

        val base = pal.large(TempColor.argb(weather.currentTemperature))
        PixelFont.draw(canvas, text, layout.temperature.x, layout.temperature.y, if (dimmed) HighContrast.dim(base, pal.background) else base, layout.tempScale)

        // Text rows.
        val dim = pal.dim(theme.dimColorRes)
        val primary = pal.color(theme.primaryColorRes)
        // What the sky is doing gets the larger type; the place is a smaller line above it.
        val heroScale = CompactArt.rowScale(listOf(content.heroLine), layout.text.w, layout.rowScale)
        val cityScale = CompactArt.rowScale(listOf(cityName), layout.text.w, maxOf(2, heroScale - 1), minScale = 2)
        val metaScale = cityScale
        val gap = maxOf(1, cityScale)
        val heights = buildList {
            add(PixelFont.ROWS * cityScale)
            add(PixelFont.ROWS * heroScale)
            if (layout.rows == 3) add(PixelFont.ROWS * metaScale)
        }
        var y = layout.text.y + (layout.text.h - (heights.sum() + (heights.size - 1) * gap)) / 2
        PixelFont.draw(canvas, CompactArt.ellipsize(cityName, layout.text.w, cityScale), layout.text.x, y, dim, cityScale)
        y += heights[0] + gap
        PixelFont.draw(canvas, CompactArt.ellipsize(content.heroLine, layout.text.w, heroScale), layout.text.x, y, primary, heroScale)
        if (layout.rows == 3) {
            y += heights[1] + gap
            MetaLineArt.render(readouts, layout.text.w, heights[2]) { pal.meta(it) }?.let {
                canvas.drawBitmap(it, layout.text.x.toFloat(), y.toFloat(), null)
            }
        }

        layout.curve?.let { box ->
            WidgetGraphics.tempCurve(context, box.w, box.h, weather.hourly, weather.daily, pal)?.let {
                canvas.drawBitmap(it, box.x.toFloat(), box.y.toFloat(), null)
            }
        }
        return WidgetGraphics.sized(context, bmp)
    }

    /**
     * The landscape layout (see [CompactArt.layoutWide]): the strip's icon, temperature, place and sky, and the next four
     * days to the right, each a column of label, icon, temperatures and — if rain is coming that day — the hours.
     * [content] is the quiet one (the sentence under the number), [detail] the standard one (readouts, rain hours).
     */
    /** The footer line the tall layout would show, chosen the same way (see [FooterContent]). */
    private fun footerLine(context: Context, appWidgetId: Int, texts: Texts, weather: WeatherApi.WeatherData): String? {
        val seed = (System.currentTimeMillis() / (60 * 60 * 1000L)).toInt() + Math.floorMod(appWidgetId, 997)
        val kind = Wmo.wmoToKind(weather.currentWeatherCode)
        return FooterContent.line(
            context, CapacitorStorage.footerSource(context), CapacitorStorage.tone(context), texts.lang,
            weather, kind, !weather.isDay, seed,
        ).takeIf { it.isNotBlank() }
    }

    fun drawWide(
        context: Context,
        appWidgetId: Int,
        widthPx: Int,
        heightPx: Int,
        cityName: String,
        weather: WeatherApi.WeatherData,
        content: WidgetContent,
        detail: WidgetContent,
        texts: Texts,
        pal: Palette,
        theme: WidgetTheme,
        dimmed: Boolean,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(max1(widthPx), max1(heightPx), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val tempText = CompactArt.temperatureText(weather.currentTemperature)
        val readouts = detail.metaReadouts
        val density = context.resources.displayMetrics.density
        val hasCurve = weather.hourly.take(WidgetGraphics.CURVE_HOURS).count { !it.temperature.isNaN() } >= WidgetGraphics.CURVE_MIN_POINTS
        val footerText = if (heightPx / density >= CompactArt.WIDE_FOOTER_MIN_HEIGHT_DP) footerLine(context, appWidgetId, texts, weather) else null
        val layout = CompactArt.layoutWide(
            widthPx, heightPx, tempText, wantMetaRow = readouts.isNotEmpty(),
            wantCurve = hasCurve && widthPx.toFloat() / heightPx >= CompactArt.WIDE_CURVE_MIN_RATIO,
            wantFooter = footerText != null,
        )
        val s = layout.strip

        // left half: exactly the strip's
        val kind = Wmo.wmoToKind(weather.currentWeatherCode)
        val iconKind = if (!weather.isDay && (kind == "sun" || kind == "partly")) "moon" else kind
        canvas.drawBitmap(WidgetGraphics.icon(context, iconKind, s.icon.w, BlinkPrefs.frame(context), pal.paper), s.icon.x.toFloat(), s.icon.y.toFloat(), null)
        val base = pal.large(TempColor.argb(weather.currentTemperature))
        PixelFont.draw(canvas, tempText, s.temperature.x, s.temperature.y, if (dimmed) HighContrast.dim(base, pal.background) else base, s.tempScale)
        val dim = pal.dim(theme.dimColorRes)
        val primary = pal.color(theme.primaryColorRes)
        val heroScale = CompactArt.rowScale(listOf(content.heroLine), s.text.w, s.rowScale)
        val cityScale = CompactArt.rowScale(listOf(cityName), s.text.w, maxOf(2, heroScale - 1), minScale = 2)
        val gap = maxOf(1, cityScale)
        val heights = buildList {
            add(PixelFont.ROWS * cityScale)
            add(PixelFont.ROWS * heroScale)
            if (s.rows == 3) add(PixelFont.ROWS * cityScale)
        }
        var y = s.text.y + (s.text.h - (heights.sum() + (heights.size - 1) * gap)) / 2
        PixelFont.draw(canvas, CompactArt.ellipsize(cityName, s.text.w, cityScale), s.text.x, y, dim, cityScale)
        y += heights[0] + gap
        PixelFont.draw(canvas, CompactArt.ellipsize(content.heroLine, s.text.w, heroScale), s.text.x, y, primary, heroScale)
        if (s.rows == 3) {
            y += heights[1] + gap
            MetaLineArt.render(readouts, s.text.w, heights[2]) { pal.meta(it) }?.let { canvas.drawBitmap(it, s.text.x.toFloat(), y.toFloat(), null) }
        }

        // the next 24 hours, with the rain against them
        layout.curve?.let { box ->
            WidgetGraphics.tempCurve(context, box.w, box.h, weather.hourly, weather.daily, pal)?.let {
                canvas.drawBitmap(it, box.x.toFloat(), box.y.toFloat(), null)
            }
        }
        // the footer, under both halves
        layout.footer?.let { box ->
            val clean = CompactArt.ellipsize(footerText.orEmpty(), box.w, layout.footerScale)
            PixelFont.draw(canvas, clean, box.x, box.y, pal.color(R.color.widget_amber), layout.footerScale)
        }

        // right half: the next four days
        val days = weather.daily.drop(detail.dayOffset).take(4)
        val line = if (pal.paper) 0x332B3B2B else 0x3355FFFF
        val washPaint = android.graphics.Paint().apply { color = if (pal.paper) 0x142B3B2B else 0x1055FFFF }
        val linePaint = android.graphics.Paint().apply { color = line }
        val amber = pal.color(R.color.widget_amber)
        val cyan = pal.color(R.color.widget_cyan)
        val cyanDim = pal.dim(R.color.widget_cyan_dim)
        val wantPop = detail.dayPop.any { it.isNotBlank() }
        // One size for the four columns, the smallest any of them needs, so no column's type is larger than its neighbour's.
        val pairs = layout.days.indices.map { i ->
            days.getOrNull(i)?.let { "${Math.round(it.tempMax)}°/${Math.round(it.tempMin)}°".replace('-', '–') } ?: "00°/00°"
        }
        val sharedScale = layout.days.indices.minOf { CompactArt.layoutDayColumn(layout.days[it], pairs[it], wantPop).scale }
        layout.days.forEachIndexed { i, box ->
            val entry = days.getOrNull(i) ?: return@forEachIndexed
            if (i == 0) canvas.drawRect(box.x.toFloat(), box.y.toFloat(), box.right.toFloat(), box.bottom.toFloat(), washPaint)
            if (i > 0) canvas.drawRect(box.x.toFloat(), layout.daySeparatorTop.toFloat(), (box.x + 1).toFloat(), layout.daySeparatorBottom.toFloat(), linePaint)
            val high = "${Math.round(entry.tempMax)}°"
            val low = "${Math.round(entry.tempMin)}°"
            val pair = "$high/$low".replace('-', '–')
            val col = CompactArt.layoutDayColumn(box, pair, wantPop, sharedScale)
            fun centred(text: String, yy: Int, color: Int, scale: Int) {
                val clean = CompactArt.ellipsize(text, box.w - 2, scale)
                PixelFont.draw(canvas, clean, box.x + (box.w - PixelFont.widthUnits(clean) * scale) / 2, yy, color, scale)
            }
            val label = if (i == 0) detail.firstDayLabel else WeatherWidgetProvider.dowAbbrev(entry.date, texts)
            centred(label, col.labelY, primary, maxOf(1, col.scale - 0))
            val icon = WidgetGraphics.icon(context, Wmo.wmoToKind(entry.weatherCode), col.iconSize, BlinkPrefs.frame(context), pal.paper)
            canvas.drawBitmap(icon, (box.x + (box.w - icon.width) / 2).toFloat(), col.iconY.toFloat(), null)
            // high in amber, a dim slash, low in cyan, as in the tall layout
            val hi = high.replace('-', '–')
            val lo = low.replace('-', '–')
            val total = PixelFont.widthUnits(pair) * col.scale
            var x = box.x + (box.w - total) / 2
            x = PixelFont.draw(canvas, hi, x, col.tempY, amber, col.scale)
            x = PixelFont.draw(canvas, "/", x, col.tempY, cyanDim, col.scale)
            PixelFont.draw(canvas, lo, x, col.tempY, cyan, col.scale)
            col.popY?.let { py ->
                val pop = detail.dayPop.getOrNull(i).orEmpty().removePrefix("▽ ")
                if (pop.isNotBlank()) centred(pop, py, WeatherWidgetProvider.popColor(pal, detail.dayPopStyle[i]), col.scale)
            }
        }
        return WidgetGraphics.sized(context, bmp)
    }
}
