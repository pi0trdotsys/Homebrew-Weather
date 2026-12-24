package dev.pi0trdotsys.homebrewweather.widget

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.pi0trdotsys.homebrewweather.R

/**
 * DEV-ONLY verification harness. Lives entirely under src/debug/ (this file and
 * its manifest registration), so it is only ever compiled into debug builds —
 * absent from release, and never reachable from the launcher (no LAUNCHER
 * intent-filter is declared for it anywhere).
 *
 * Exists because dragging a widget onto a home screen to eyeball a layout change
 * is fragile to automate and only ever proves one size. This seeds fake
 * (deliberately worst-case) weather data into [WidgetPrefs]' cache for a
 * throwaway appWidgetId, flips [WeatherWidgetProvider.debugForceOfflineCache] so
 * [WeatherWidgetProvider.buildRemoteViews] skips the live network fetch and reads
 * that cache instead, then inflates the *actual* returned RemoteViews tree into
 * a container per entry in [SIZES] — the same real code path production uses,
 * not a hand-copied approximation.
 *
 * [SIZES] is the point: the widget is now sized continuously from its granted
 * footprint (see [WidgetMetrics]), so the thing worth checking is the *range*,
 * not one blessed size. The list deliberately spans from the declared
 * minResize up past what real launchers grant, and includes the exact
 * 368x176dp a real device was measured at.
 *
 * Launch with:
 *   adb shell am start -n dev.pi0trdotsys.homebrewweather.debug/dev.pi0trdotsys.homebrewweather.widget.WidgetPreviewDebugActivity
 * (debug builds carry the ".debug" applicationId suffix and install next to
 * the release app, so this never disturbs a real home-screen widget)
 * then inspect with:
 *   adb exec-out screencap -p > preview.png
 */
class WidgetPreviewDebugActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        seedFakeData(FAKE_WIDGET_ID)

        // `--ez onething true|false` switches the strip's "one thing" mode, the way the app's setting does.
        if (intent.hasExtra("onething")) {
            getSharedPreferences("CapacitorStorage", MODE_PRIVATE).edit()
                .putString("settings:strip-one-thing", intent.getBooleanExtra("onething", false).toString()).apply()
        }

        // `--ez crt true|false` switches the retro screen overlay, the way the app's setting does.
        if (intent.hasExtra("crt")) {
            getSharedPreferences("CapacitorStorage", MODE_PRIVATE).edit()
                .putString("settings:crt", intent.getBooleanExtra("crt", false).toString()).apply()
        }

        // `--ez reapply true` checks what a launcher does with two renders of the live scene in a row (see reapplyCheck).
        if (intent.getBooleanExtra("reapply", false)) {
            reapplyCheck()
            finish()
            return
        }

        // `--es sample <kind>` posts one sample alert (see WeatherNotifier.sendSample) and closes again.
        intent.getStringExtra("sample")?.let { kind ->
            if (kind == "pictures") {
                // the expanded-alert pictures as files, to look at without the shade: files/pictures/<kind>.png
                val dir = java.io.File(filesDir, "pictures").apply { mkdirs() }
                for ((name, pair) in listOf(
                    "frost" to (R.drawable.ic_stat_snow to "-3°"), "heat" to (R.drawable.ic_stat_sun to "34°"),
                    "wind" to (R.drawable.ic_stat_wind to "68 km/h"), "storm" to (R.drawable.ic_stat_bolt to "STORM"),
                    "ice" to (R.drawable.ic_stat_snow to "ICE"),
                )) {
                    java.io.FileOutputStream(java.io.File(dir, "$name.png")).use {
                        NotifPicture.render(this, pair.first, pair.second).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                    }
                }
                finish()
                return
            }
            val ok = WeatherNotifier.sendSample(this, kind)
            android.util.Log.i("HbwSample", "sample $kind posted=$ok")
            finish()
            return
        }

        // `--es shot <name>` shows that one README picture in a real window, at (SHOT_LEFT_DP, SHOT_TOP_DP), on
        // black, so it can be screenshotted and cropped (the offscreen export below lets a few text views go
        // missing, which a real window does not). `--ei w 300 --ei h 220` draws it at another size, `--ef font 1.5` with
        // another system font size, `--es lang pl|en` in another language and the `raining*` ones with `--ei temp -12` at
        // another temperature, all without touching the phone's settings.
        intent.getStringExtra("shot")?.let { name ->
            showShot(name)
            return
        }

        // `adb shell am start -n <pkg>/.widget.WidgetPreviewDebugActivity --ez export true` renders the README's
        // widget pictures to files/readme/*.png (see exportReadmeShots) and closes again.
        if (intent.getBooleanExtra("export", false)) {
            WeatherWidgetProvider.debugForceOfflineCache = true
            try {
                exportReadmeShots()
            } finally {
                WeatherWidgetProvider.debugForceOfflineCache = false
            }
            finish()
            return
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        root.addView(caption("DEBUG: widget size matrix (dev-only, not shipped)", Color.parseColor("#ff5555")))
        addIconSheet(root)

        WeatherWidgetProvider.debugForceOfflineCache = true
        try {
            SIZES.forEach { (label, w, h, hideBanner, density, data, places, appearance, backdrop, compact) ->
                root.addView(
                    caption(
                        "${w}x${h}dp · ${density.label} · ${data.name.lowercase()} — $label",
                        Color.parseColor("#33ff66"),
                    ),
                )

                // Stand in for the host's onAppWidgetOptionsChanged: a fake id
                // that was never really placed can't receive one, and
                // WidgetSize.resolve falls back to exactly these prefs when the
                // host has no live options for an id.
                WidgetPrefs.setLastKnownMinWidthDp(this, FAKE_WIDGET_ID, w)
                WidgetPrefs.setLastKnownMinHeightDp(this, FAKE_WIDGET_ID, h)
                WidgetPrefs.setDensity(this, FAKE_WIDGET_ID, density)
                WidgetPrefs.setAppearance(this, FAKE_WIDGET_ID, appearance)
                WidgetPrefs.setBackdrop(this, FAKE_WIDGET_ID, backdrop)
                // A widget with several places shows "n/m" and the setup button.
                WidgetPrefs.setPlaceState(
                    this,
                    FAKE_WIDGET_ID,
                    Places.State(if (places) FAKE_PLACES else FAKE_PLACES.take(1), 0),
                )
                WidgetPrefs.setCachedWeather(
                    this,
                    FAKE_WIDGET_ID,
                    weatherFor(data),
                )

                val rv = if (compact != null) CompactWidgets.build(applicationContext, FAKE_WIDGET_ID, compact)
                else WeatherWidgetProvider.buildRemoteViews(applicationContext, FAKE_WIDGET_ID)
                // The status banner is a real content overlay by design, so one
                // render per size with it hidden proves the rows underneath have
                // no independent clipping.
                if (hideBanner) rv.setViewVisibility(R.id.widget_status_banner, View.GONE)

                val container = FrameLayout(this).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(w), dp(h)).apply {
                        topMargin = dp(6)
                        bottomMargin = dp(10)
                    }
                    setBackgroundColor(Color.parseColor("#181818"))
                }
                container.addView(rv.apply(applicationContext, container))
                root.addView(container)
            }
        } finally {
            // Don't leave the process-wide debug seam flipped on beyond this screen.
            WeatherWidgetProvider.debugForceOfflineCache = false
        }

        setContentView(
            ScrollView(this).apply {
                setBackgroundColor(Color.BLACK)
                isFillViewport = true
                addView(
                    root,
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ),
                )
            },
        )
    }

    /**
     * Every pixel-icon kind, at the two sizes the widget actually draws them
     * and across all four animation frames.
     *
     * The size matrix below only ever exercises whichever kinds the fake
     * forecast happens to contain, at whatever frame the blink tick left
     * persisted — so before this existed there was no way to look at, say,
     * the fog icon, or to see a sun's twinkle frame next to its full frame.
     * That is exactly how the previous grids shipped with a storm cloud
     * almost the same colour as the widget background.
     *
     * Left column is the 4-day grid size, right column the hero size.
     */
    private fun addIconSheet(root: LinearLayout) {
        root.addView(caption("pixel icons — grid size (20dp) / hero size (30dp), frames 0-3", Color.parseColor("#55ffff")))
        PixelIcons.ICONS.keys.forEach { kind ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = dp(4) }
                setBackgroundColor(Color.parseColor("#0a0f0a"))
                setPadding(dp(4), dp(3), dp(4), dp(3))
            }
            row.addView(
                TextView(this).apply {
                    text = kind.padEnd(8)
                    setTextColor(Color.parseColor("#4a6a4a"))
                    typeface = android.graphics.Typeface.MONOSPACE
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                },
            )
            listOf(20, 30).forEach { sizeDp ->
                for (frame in 0 until 4) {
                    row.addView(
                        android.widget.ImageView(this).apply {
                            setImageBitmap(WidgetGraphics.icon(context, kind, dp(sizeDp), frame))
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                            ).apply { marginEnd = dp(5) }
                        },
                    )
                }
            }
            root.addView(row)
        }
    }

    private fun caption(text: String, color: Int) = TextView(this).apply {
        this.text = text
        setTextColor(color)
        typeface = android.graphics.Typeface.MONOSPACE
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        gravity = Gravity.START
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = dp(10) }
    }

    private fun dp(value: Int): Int =
        Math.round(value * resources.displayMetrics.density)

    private data class Shot(
        val name: String,
        val widthDp: Int,
        val heightDp: Int,
        val data: Data,
        val density: WidgetDensity = WidgetDensity.STANDARD,
        val appearance: WidgetAppearance = WidgetAppearance.DARK,
        val backdrop: WidgetBackdrop = WidgetBackdrop.NONE,
        val compact: CompactKind? = null,
        /** The system font size to draw it with. */
        val font: Float = 1f,
        /** Drawn while the rain was still to come, then brought up to date by the minute tick, on top of that render. */
        val tick: Boolean = false,
    )

    private fun weatherFor(data: Data): WeatherApi.WeatherData = when (data) {
        Data.NONE -> CALM_DAY // never cached: see showShot
        Data.CALM -> CALM_DAY
        Data.EVENTFUL -> EVENTFUL_DAY
        Data.EVENING -> EVENING
        Data.STORM -> EVENTFUL_DAY.copy(currentWeatherCode = 95)
        Data.CLEAR_NIGHT -> CALM_DAY.copy(isDay = false, currentWeatherCode = 0)
        Data.SUNNY -> CALM_DAY.copy(currentWeatherCode = 0)
        Data.OVERCAST -> CALM_DAY.copy(currentWeatherCode = 3)
        Data.FOGGY -> CALM_DAY.copy(currentWeatherCode = 45)
        Data.RAIN_SOON -> CALM_DAY.copy(
            currentWeatherCode = 3, currentTemperature = 14.0, apparentTemperature = 12.0, utcOffsetSeconds = 0,
            nowcast = quarterHours(wet = 2..11), daily = realDates(CALM_DAY.daily),
        )
        // the longest sentence under the temperature, with the air quality beside it; no hours, because the calm day's are
        // long past and the last of them would be taken for the current weather
        Data.RAINING -> CALM_DAY.copy(
            currentWeatherCode = 61, currentTemperature = intent.getIntExtra("temp", 4).toDouble(), apparentTemperature = 0.0,
            usAqi = 62, utcOffsetSeconds = 0, hourly = emptyList(), nowcast = quarterHours(wet = 0..2), daily = realDates(CALM_DAY.daily),
        )
        // the sun sets at this very minute (UTC clock, offset 0), so the golden-hour glow is at full strength
        Data.SUNSET -> CALM_DAY.copy(
            currentWeatherCode = 0, utcOffsetSeconds = 0,
            daily = realDates(CALM_DAY.daily).let { days ->
                val now = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm", java.util.Locale.US)
                    .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date())
                listOf(days.first().copy(sunset = now)) + days.drop(1)
            },
        )
        Data.COLD_NIGHT -> CALM_DAY.copy(isDay = false, currentWeatherCode = 0, currentTemperature = -7.0, apparentTemperature = -12.0)
        Data.SNOWING -> CALM_DAY.copy(currentWeatherCode = 73, currentTemperature = -2.0, apparentTemperature = -6.0)
        Data.SIGNALS -> EVENTFUL_DAY.copy(
            climate = ClimateNote(deltaMaxC = 8.0, firstFrost = true), smog = SmogReading(4, "Wroclaw", 4, 3),
            utcOffsetSeconds = 0, daily = realDates(EVENTFUL_DAY.daily),
            hourly = (0 until 24).map { i ->
                val t = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:00", java.util.Locale.US)
                    .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
                    .format(java.util.Date(System.currentTimeMillis() + i * 3_600_000L))
                val pop = EVENTFUL_DAY.hourly.getOrNull(i)?.precipitationProbability ?: 0
                WeatherApi.HourlyEntry(t, pop, if (pop >= 60) 61 else 2, 12.0 + 6.0 * Math.sin((i - 3) * Math.PI / 12), true, if (pop >= 60) 0.6 else 0.0)
            },
        )
    }

    /** [days] with their dates moved to today and the days after it (UTC), so a forecast read at UTC+0 keeps them. */
    private fun realDates(days: List<WeatherApi.DailyEntry>): List<WeatherApi.DailyEntry> = days.mapIndexed { i, d ->
        val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
            .format(java.util.Date(System.currentTimeMillis() + i * 86_400_000L))
        d.copy(date = date, sunrise = d.sunrise?.let { "${date}T${it.substringAfter('T')}" }, sunset = d.sunset?.let { "${date}T${it.substringAfter('T')}" })
    }

    /**
     * Renders the pictures the README shows — real widgets, through the production code, at this device's
     * density — to PNG files in this app's files/readme/. Pull them with
     * `adb exec-out run-as <pkg> cat files/readme/<name>.png > <name>.png`.
     */
    private fun exportReadmeShots() {
        val dir = java.io.File(filesDir, "readme").apply { mkdirs() }
        val shots = readmeShots()
        WidgetPrefs.setCity(this, FAKE_WIDGET_ID, WidgetCity(lat = 51.1079, lon = 17.0385, name = "Wrocław", isLive = false))
        for (shot in shots) {
            WidgetPrefs.setLastKnownMinWidthDp(this, FAKE_WIDGET_ID, shot.widthDp)
            WidgetPrefs.setLastKnownMinHeightDp(this, FAKE_WIDGET_ID, shot.heightDp)
            WidgetPrefs.setDensity(this, FAKE_WIDGET_ID, shot.density)
            WidgetPrefs.setAppearance(this, FAKE_WIDGET_ID, shot.appearance)
            WidgetPrefs.setBackdrop(this, FAKE_WIDGET_ID, shot.backdrop)
            WidgetPrefs.setPlaceState(this, FAKE_WIDGET_ID, Places.State(listOf(WidgetCity(lat = 51.1079, lon = 17.0385, name = "Wrocław", isLive = false)), 0))
            WidgetPrefs.setCachedWeather(this, FAKE_WIDGET_ID, weatherFor(shot.data))
            val rv = if (shot.compact != null) CompactWidgets.build(applicationContext, FAKE_WIDGET_ID, shot.compact)
            else WeatherWidgetProvider.buildRemoteViews(applicationContext, FAKE_WIDGET_ID)
            // No banner in a picture: it is a transient overlay.
            if (shot.compact == null) rv.setViewVisibility(R.id.widget_status_banner, View.GONE)

            val w = dp(shot.widthDp)
            val h = dp(shot.heightDp)
            val container = FrameLayout(this)
            container.addView(rv.apply(applicationContext, container))
            // Two layout passes: some views only get their final size on the second (a host does this on its own).
            repeat(2) {
                forceLayoutAll(container)
                container.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                container.layout(0, 0, w, h)
            }
            val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            container.draw(android.graphics.Canvas(bmp))
            java.io.File(dir, "${shot.name}.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun readmeShots(): List<Shot> = listOf(
            Shot("full", 368, 176, Data.EVENTFUL, WidgetDensity.FULL),
            Shot("calm", 368, 176, Data.CALM),
            Shot("rain", 368, 176, Data.RAIN_SOON),
            Shot("paper", 368, 176, Data.EVENTFUL, WidgetDensity.FULL, WidgetAppearance.PAPER),
            Shot("paper-sunny", 368, 176, Data.SUNNY, appearance = WidgetAppearance.PAPER),
            Shot("live-storm", 368, 176, Data.STORM, backdrop = WidgetBackdrop.LIVE),
            Shot("live-night", 368, 176, Data.CLEAR_NIGHT, backdrop = WidgetBackdrop.LIVE),
            Shot("live-sun", 368, 176, Data.SUNNY, backdrop = WidgetBackdrop.LIVE),
            Shot("live-sunset", 368, 176, Data.SUNSET, backdrop = WidgetBackdrop.LIVE),
            Shot("city", 368, 176, Data.CALM, backdrop = WidgetBackdrop.CITY),
            Shot("wide", 410, 96, Data.EVENTFUL),
            Shot("wide-curve", 640, 110, Data.SIGNALS),
            Shot("full-signals", 368, 176, Data.SIGNALS, WidgetDensity.FULL),
            Shot("standard-signals", 368, 176, Data.SIGNALS),
            Shot("no-data", 368, 176, Data.NONE),
            Shot("wide-paper", 410, 110, Data.RAIN_SOON, appearance = WidgetAppearance.PAPER),
            Shot("wide-night", 410, 88, Data.CLEAR_NIGHT),
            Shot("temp-rain", 72, 72, Data.RAIN_SOON, compact = CompactKind.TEMP),
            Shot("temp-quiet", 72, 72, Data.CALM, compact = CompactKind.TEMP),
            Shot("temp-cold", 72, 72, Data.COLD_NIGHT, compact = CompactKind.TEMP),
            Shot("temp-paper", 72, 72, Data.SUNNY, appearance = WidgetAppearance.PAPER, compact = CompactKind.TEMP),
            Shot("strip", 360, 72, Data.RAIN_SOON, compact = CompactKind.STRIP),
            Shot("strip-sunny", 360, 72, Data.SUNNY, appearance = WidgetAppearance.PAPER, compact = CompactKind.STRIP),
            Shot("strip-night", 360, 72, Data.COLD_NIGHT, compact = CompactKind.STRIP),
            Shot("raining", 368, 176, Data.RAINING),
            Shot("raining-tick", 368, 220, Data.RAINING, tick = true),
            Shot("raining-large-font", 368, 176, Data.RAINING, font = 1.5f),
            Shot("raining-small", 250, 110, Data.RAINING),
            Shot("wide-raining", 410, 96, Data.RAINING),
            Shot("strip-raining", 250, 72, Data.RAINING, compact = CompactKind.STRIP),
        )

    private fun showShot(name: String) {
        val all = readmeShots()
        val named = all.first { it.name == name }
        val shot = named.copy(
            widthDp = intent.getIntExtra("w", named.widthDp),
            heightDp = intent.getIntExtra("h", named.heightDp),
            font = intent.getFloatExtra("font", named.font),
        )
        intent.getStringExtra("lang")?.let {
            getSharedPreferences("CapacitorStorage", MODE_PRIVATE).edit().putString("settings:lang", it).commit()
        }
        val context = applicationContext.createConfigurationContext(
            android.content.res.Configuration(resources.configuration).apply { fontScale = shot.font },
        )
        // A different fake widget per picture: the footer line varies with the widget id, like it does between real widgets.
        val widgetId = FAKE_WIDGET_ID - all.indexOf(named) * 3
        WeatherWidgetProvider.debugForceOfflineCache = true
        try {
            WidgetPrefs.setCity(this, widgetId, WidgetCity(lat = 51.1079, lon = 17.0385, name = "Wrocław", isLive = false))
            WidgetPrefs.setLastKnownMinWidthDp(this, widgetId, shot.widthDp)
            WidgetPrefs.setLastKnownMinHeightDp(this, widgetId, shot.heightDp)
            WidgetPrefs.setDensity(this, widgetId, shot.density)
            WidgetPrefs.setAppearance(this, widgetId, shot.appearance)
            WidgetPrefs.setBackdrop(this, widgetId, shot.backdrop)
            val here = WidgetCity(lat = 51.1079, lon = 17.0385, name = "Wrocław", isLive = false)
            // `--ei places N` shows the header's place dots (N places, the second one current)
            val n = intent.getIntExtra("places", 1)
            WidgetPrefs.setPlaceState(this, widgetId, Places.State(List(n) { here }, if (n > 1) 1 else 0))
            val weather = weatherFor(shot.data)
            val first = if (!shot.tick) weather
            else weather.copy(currentWeatherCode = 3, nowcast = weatherFor(Data.RAIN_SOON).nowcast)
            if (shot.data != Data.NONE) WidgetPrefs.setCachedWeather(this, widgetId, first)
            val rv = if (shot.compact != null) CompactWidgets.build(context, widgetId, shot.compact)
            else WeatherWidgetProvider.buildRemoteViews(context, widgetId)
            if (shot.compact == null) rv.setViewVisibility(R.id.widget_status_banner, View.GONE)
            val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
            val box = FrameLayout(this)
            box.addView(rv.apply(context, box))
            if (shot.tick) {
                WidgetPrefs.setCachedWeather(this, widgetId, weather)
                WeatherWidgetProvider.tickViews(context, widgetId, cursorOn = true, frame = 0).reapply(context, box.getChildAt(0))
            }
            root.addView(box, FrameLayout.LayoutParams(dp(shot.widthDp), dp(shot.heightDp)).apply {
                leftMargin = dp(SHOT_LEFT_DP)
                topMargin = dp(SHOT_TOP_DP)
            })
            setContentView(root)
            box.post { logCuts(shot, box) }
        } finally {
            WeatherWidgetProvider.debugForceOfflineCache = false
        }
    }

    /** Logs (tag HbwShot) each text that lost its end and each row that left the widget: easy to miss in a picture. */
    private fun logCuts(shot: Shot, box: ViewGroup) {
        val cuts = mutableListOf<String>()
        fun visit(v: View) {
            if (!v.isShown) return
            if (v is TextView) v.layout?.let { l -> if ((0 until l.lineCount).any { l.getEllipsisCount(it) > 0 }) cuts += "'${v.text}' is cut" }
            if (v is ViewGroup) (0 until v.childCount).forEach { visit(v.getChildAt(it)) }
        }
        visit(box)
        box.findViewById<ViewGroup>(R.id.widget_content)?.let { content ->
            val last = (0 until content.childCount).map { content.getChildAt(it) }.filter { it.isShown }.maxOf { it.bottom }
            val over = last - (content.height - content.paddingBottom)
            if (over > 0) cuts += "the rows are ${"%.1f".format(over / resources.displayMetrics.density)}dp too tall"
        }
        android.util.Log.i("HbwShot", "${shot.name} ${shot.widthDp}x${shot.heightDp} font ${shot.font}: ${cuts.joinToString().ifEmpty { "whole" }}")
    }

    /**
     * A launcher does not inflate a widget again for every update: when the layout is the same it *reapplies* the
     * new RemoteViews' actions to the view it already has. This applies a sunny render of the live scene, then
     * reapplies a snowy one, and logs how many frames the scene's flipper holds after each (tag ReapplyCheck).
     */
    private fun reapplyCheck() {
        WeatherWidgetProvider.debugForceOfflineCache = true
        try {
            WidgetPrefs.setCity(this, FAKE_WIDGET_ID, WidgetCity(lat = 51.1079, lon = 17.0385, name = "Wrocław", isLive = false))
            WidgetPrefs.setLastKnownMinWidthDp(this, FAKE_WIDGET_ID, 368)
            WidgetPrefs.setLastKnownMinHeightDp(this, FAKE_WIDGET_ID, 176)
            WidgetPrefs.setBackdrop(this, FAKE_WIDGET_ID, WidgetBackdrop.LIVE)
            WidgetPrefs.setPlaceState(this, FAKE_WIDGET_ID, Places.State(listOf(WidgetCity(lat = 51.1079, lon = 17.0385, name = "Wrocław", isLive = false)), 0))
            fun render(data: Data): android.widget.RemoteViews {
                WidgetPrefs.setCachedWeather(this, FAKE_WIDGET_ID, weatherFor(data))
                return WeatherWidgetProvider.buildRemoteViews(applicationContext, FAKE_WIDGET_ID)
            }
            fun frames(v: View): Int = (v.findViewById<android.widget.ViewFlipper>(R.id.widget_scene_flipper)).childCount
            val box = FrameLayout(this)
            val view = render(Data.SUNNY).apply(applicationContext, box)
            android.util.Log.i("ReapplyCheck", "sunny: ${frames(view)} frames")
            render(Data.SNOWING).reapply(applicationContext, view)
            android.util.Log.i("ReapplyCheck", "then snowing (reapplied): ${frames(view)} frames, flipper visible=${view.findViewById<View>(R.id.widget_scene_flipper).visibility == View.VISIBLE}")
            render(Data.OVERCAST.let { Data.CALM }).reapply(applicationContext, view)
            android.util.Log.i("ReapplyCheck", "then partly cloudy (reapplied): ${frames(view)} frames")
        } finally {
            WeatherWidgetProvider.debugForceOfflineCache = false
        }
    }

    private fun forceLayoutAll(v: View) {
        v.forceLayout()
        if (v is ViewGroup) for (i in 0 until v.childCount) forceLayoutAll(v.getChildAt(i))
    }

    private fun seedFakeData(fakeWidgetId: Int) {
        WidgetPrefs.setCity(
            this,
            fakeWidgetId,
            WidgetCity(lat = 52.2297, lon = 21.0122, name = "Warszawa-Śródmieście", isLive = false),
        )
    }

    private enum class Data { CALM, EVENTFUL, EVENING, STORM, CLEAR_NIGHT, SUNNY, OVERCAST, FOGGY, RAIN_SOON, RAINING, COLD_NIGHT, SNOWING, SIGNALS, NONE, SUNSET }

    private data class Preview(
        val label: String,
        val widthDp: Int,
        val heightDp: Int,
        val hideBanner: Boolean = true,
        val density: WidgetDensity = WidgetDensity.STANDARD,
        val data: Data = Data.EVENTFUL,
        val places: Boolean = false,
        val appearance: WidgetAppearance = WidgetAppearance.DARK,
        val backdrop: WidgetBackdrop = WidgetBackdrop.NONE,
        val compact: CompactKind? = null,
    )

    companion object {
        private const val FAKE_WIDGET_ID = -777
        private const val SHOT_LEFT_DP = 8
        private const val SHOT_TOP_DP = 90

        private val FAKE_PLACES = listOf(
            WidgetCity(lat = 52.2297, lon = 21.0122, name = "Warszawa-Śródmieście", isLive = false),
            WidgetCity(lat = 50.0647, lon = 19.9450, name = "Kraków", isLive = false),
            WidgetCity(lat = 51.0, lon = 17.0, name = "Piekoszów", isLive = true),
        )

        private fun hours(vararg pops: Int, codes: List<Int> = emptyList(), base: Double = 18.0) =
            pops.mapIndexed { i, p ->
                WeatherApi.HourlyEntry(
                    time = "2026-07-31T%02d:00".format((11 + i) % 24),
                    precipitationProbability = p,
                    weatherCode = codes.getOrNull(i) ?: if (p >= 50) 61 else 2,
                    // A day's rise and fall, warmest mid-afternoon, so the 24-hour curve has a shape.
                    temperature = base + 6.0 * kotlin.math.sin((((11 + i) % 24) - 9) * Math.PI / 12.0),
                    isDay = ((11 + i) % 24) in 6..20,
                )
            }

        /**
         * A settled, dry, ordinary day — the case the widget used to shout on
         * and now should be quiet about. Modelled on the real forecast the
         * device showed for Tolox (30-33° highs, 18-21° lows, AQI 36, no rain).
         */
        private val CALM_DAY = WeatherApi.WeatherData(
            isDay = true,
            currentWeatherCode = 1,
            currentTemperature = 27.0,
            apparentTemperature = 25.0,
            humidityPercent = 40,
            windSpeedKmh = 4.0,
            currentPrecipitationProbability = 0,
            usAqi = 36,
            daily = listOf(
                WeatherApi.DailyEntry("2026-07-31", 1, 31.0, 18.0, 0, sunrise = "2026-07-31T05:31", sunset = "2026-07-31T21:05"),
                WeatherApi.DailyEntry("2026-08-01", 1, 30.0, 18.0, 0, sunrise = "2026-08-01T05:33", sunset = "2026-08-01T21:03"),
                WeatherApi.DailyEntry("2026-08-02", 2, 33.0, 18.0, 0),
                WeatherApi.DailyEntry("2026-08-03", 3, 32.0, 21.0, 0),
            ),
            hourly = hours(*IntArray(24), base = 24.0),
        )

        /**
         * Deliberately worst-case sample data: long city name, every icon kind
         * including a sub-zero day, the longest AQI category, 100% PoP, rain
         * arriving this afternoon, strong wind, feels-like well below the
         * thermometer — everything the standard density has a rule for, all at
         * once, so the layout is stress-tested against real content widths.
         */
        private val EVENTFUL_DAY = WeatherApi.WeatherData(
            isDay = true,
            currentWeatherCode = 3,
            currentTemperature = 18.0,
            apparentTemperature = 13.0,
            humidityPercent = 94,
            windSpeedKmh = 42.0,
            currentPrecipitationProbability = 20,
            usAqi = 142, // -> "sensitive", the longest short AQI label
            windGustKmh = 71.0,
            pollen = WeatherApi.PollenReading(birch = 150.0, grass = 12.0),
            official = listOf(
                WeatherApi.OfficialWarning("harness", "Frost", 1, "2026-07-31T15:00", "2026-08-01T01:00", "Frost is forecast."),
            ),
            daily = listOf(
                WeatherApi.DailyEntry("2026-07-31", 61, 22.0, 14.0, 70, precipitationSumMm = 11.0, uvIndexMax = 9.0, windGustMaxKmh = 71.0, sunrise = "2026-07-31T05:31", sunset = "2026-07-31T21:05"),
                WeatherApi.DailyEntry("2026-08-01", 2, 22.0, 11.0, 12, sunrise = "2026-08-01T05:33", sunset = "2026-08-01T21:03"),
                WeatherApi.DailyEntry("2026-08-02", 95, 19.0, 9.0, 100),
                WeatherApi.DailyEntry("2026-08-03", 71, -2.0, -8.0, 45),
            ),
            // A 4.5 mm peak makes the afternoon spell a downpour ("ulewa"), 11 mm in all.
            hourly = hours(20, 20, 30, 40, 80, 90, 70, 60, 20, 10, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
                .mapIndexed { i, h ->
                    h.copy(precipitationMm = listOf(0.0, 0.0, 0.1, 0.2, 2.0, 4.5, 3.0, 1.5)
                        .getOrElse(i) { 0.0 })
                },
        )

        /**
         * 23:00, dry for the rest of today, rain tomorrow 13-20 and again
         * later — the case that put tomorrow's rain under tonight's
         * temperature. Now: the grid starts at "jutro", and the widest window
         * text ("▽ 13–20+") sits under it.
         */
        private val EVENING = CALM_DAY.copy(
            isDay = false,
            currentWeatherCode = 3,
            currentTemperature = 22.0,
            daily = listOf(
                WeatherApi.DailyEntry("2026-07-31", 3, 26.0, 22.0, 0),
                WeatherApi.DailyEntry("2026-08-01", 95, 23.0, 20.0, 90),
                WeatherApi.DailyEntry("2026-08-02", 3, 25.0, 20.0, 60),
                WeatherApi.DailyEntry("2026-08-03", 3, 25.0, 21.0, 10),
                WeatherApi.DailyEntry("2026-08-04", 3, 24.0, 19.0, 0),
            ),
            // From 23:00 on the 31st: dry to 13:00 on the 1st, wet 13-19, dry
            // 20-21, wet again 22-23; the 2nd a storm 10-11.
            hourly = (23..71).map { h ->
                val hod = h % 24
                val day = h / 24
                val wet = (day == 1 && (hod in 13..19 || hod >= 22)) || (day == 2 && hod in 10..11)
                WeatherApi.HourlyEntry(
                    time = "2026-%sT%02d:00".format(listOf("07-31", "08-01", "08-02")[day], hod),
                    precipitationProbability = if (wet) 80 else 0,
                    // The 2nd's spell is a storm, so the harness shows both colours.
                    weatherCode = if (!wet) 3 else if (day == 2) 95 else 61,
                )
            },
        )

        /** Three hours in fifteen-minute steps from the real clock, raining in the [wet] ones; step 0 is the one we are in. */
        private fun quarterHours(wet: IntRange): List<RainNowcast.Step> {
            val now = System.currentTimeMillis()
            val quarter = now - now % (15 * 60_000L)
            return (0 until 12).map { i ->
                RainNowcast.Step(WeatherApi.localMinuteIso(quarter + i * 15 * 60_000L, 0), if (i in wet) 1.2 else 0.0)
            }
        }

        private val SIZES = listOf(
            Preview("1x1 temperature, a warning to show", 72, 72, compact = CompactKind.TEMP),
            Preview("1x1 temperature, rain in 20 min", 72, 72, data = Data.RAIN_SOON, compact = CompactKind.TEMP),
            Preview("1x1 temperature, raining", 72, 72, data = Data.RAINING, compact = CompactKind.TEMP),
            Preview("1x1 temperature, quiet day", 72, 72, data = Data.CALM, compact = CompactKind.TEMP),
            Preview("1x1 temperature, cold night", 72, 72, data = Data.COLD_NIGHT, compact = CompactKind.TEMP),
            Preview("1x1 temperature on paper, 110dp", 110, 110, data = Data.RAIN_SOON, appearance = WidgetAppearance.PAPER, compact = CompactKind.TEMP),
            Preview("4x1 strip, a lot going on", 300, 72, compact = CompactKind.STRIP),
            Preview("4x1 strip, rain in 20 min", 368, 72, data = Data.RAIN_SOON, compact = CompactKind.STRIP),
            Preview("4x1 strip, raining", 250, 72, data = Data.RAINING, compact = CompactKind.STRIP),
            Preview("4x1 strip, quiet day, narrow", 250, 56, data = Data.CALM, compact = CompactKind.STRIP),
            Preview("4x1 strip on paper", 368, 72, data = Data.SUNNY, appearance = WidgetAppearance.PAPER, compact = CompactKind.STRIP),
            Preview("4x1 strip, cold night", 300, 72, data = Data.COLD_NIGHT, compact = CompactKind.STRIP),
            Preview("live scene: sun", 368, 176, data = Data.SUNNY, backdrop = WidgetBackdrop.LIVE),
            Preview("live scene: partly cloudy", 368, 176, data = Data.CALM, backdrop = WidgetBackdrop.LIVE),
            Preview("live scene: overcast", 368, 176, data = Data.OVERCAST, backdrop = WidgetBackdrop.LIVE),
            Preview("live scene: fog", 368, 176, data = Data.FOGGY, backdrop = WidgetBackdrop.LIVE),
            Preview("live scene: sun on paper", 368, 176, data = Data.SUNNY, appearance = WidgetAppearance.PAPER, backdrop = WidgetBackdrop.LIVE),
            Preview("live scene: storm (dark)", 368, 176, data = Data.STORM, backdrop = WidgetBackdrop.LIVE),
            Preview("live scene: stars", 368, 176, data = Data.CLEAR_NIGHT, backdrop = WidgetBackdrop.LIVE),
            Preview("paper: everything happening", 368, 176, appearance = WidgetAppearance.PAPER, density = WidgetDensity.FULL),
            Preview("paper: ordinary day, minimal", 368, 120, appearance = WidgetAppearance.PAPER, data = Data.CALM, density = WidgetDensity.MINIMAL),
            Preview("auto by day = paper, with places", 368, 176, appearance = WidgetAppearance.AUTO, places = true),
            Preview("auto at night = dark, stars", 368, 176, appearance = WidgetAppearance.AUTO, data = Data.CLEAR_NIGHT, backdrop = WidgetBackdrop.SCENE),
            Preview("scene: storm (dark)", 368, 176, data = Data.STORM, backdrop = WidgetBackdrop.SCENE),
            Preview("scene: storm (paper)", 368, 176, data = Data.STORM, appearance = WidgetAppearance.PAPER, backdrop = WidgetBackdrop.SCENE),
            Preview("evening: rain pinned to tomorrow", 368, 176, data = Data.EVENING),
            Preview("evening, minimal", 368, 176, density = WidgetDensity.MINIMAL, data = Data.EVENING),
            Preview("evening at minResize", 180, 90, data = Data.EVENING),
            Preview("evening, narrow square", 170, 170, data = Data.EVENING),
            Preview("real device, ordinary day", 368, 176, data = Data.CALM),
            Preview("real device, raining", 368, 176, data = Data.RAINING),
            Preview("raining, the sentence on its own row", 300, 176, data = Data.RAINING),
            Preview("real device, everything happening at once", 368, 176),
            Preview("real device, every readout", 368, 176, density = WidgetDensity.FULL),
            Preview("real device, several places (n/m + setup button)", 368, 176, places = true),
            Preview("several places at minResize", 180, 90, places = true),
            Preview("real device, temperature and 4 days", 368, 176, density = WidgetDensity.MINIMAL),
            Preview("status-banner overlay showing", 368, 176, hideBanner = false),
            Preview("declared default (minWidth x minHeight)", 250, 165),
            Preview("wide and short — a squashed resize", 368, 110),
            Preview("declared minResize", 180, 90),
            Preview("narrow square — a 2x2-ish placement", 170, 170),
            Preview("generous — taller than anything declared", 300, 260),
            Preview("generous, full density", 300, 260, density = WidgetDensity.FULL),
        )
    }
}
