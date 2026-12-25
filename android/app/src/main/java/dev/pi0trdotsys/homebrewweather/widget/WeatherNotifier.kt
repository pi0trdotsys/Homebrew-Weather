package dev.pi0trdotsys.homebrewweather.widget

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.pi0trdotsys.homebrewweather.MainActivity
import dev.pi0trdotsys.homebrewweather.R
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Evaluates the notification rules as a side effect of a *fresh* per-widget
 * weather fetch — called from [WeatherWidgetProvider.buildRemoteViews] right
 * after a successful (non-cached) [WeatherApi.fetchWeather] call, so it
 * piggybacks on the existing WeatherWorker periodic refresh (and manual/
 * configure refreshes) instead of running its own polling loop.
 *
 * ## What it sends
 *
 * - **Rain soon** — rain or a storm due within about an hour (see
 *   [checkRainSoon]). It used to fire only once it had *already started*
 *   raining, which is when you no longer need telling.
 * - **Rain stopping** — the other half: after a spell of at least two hours,
 *   when it's about to stop (see [RainStop]). Both ride the rain toggle.
 * - **Morning brief** — one summary of the day ([MorningBrief]), replacing the
 *   separate high / low / swing / air-quality alerts.
 * - **Evening preview** — opt-in, tomorrow in one line ([EveningPreview]).
 * - **Severe weather** — storm, hail, violent gusts and extreme heat, as soon as
 *   one is in the forecast ([SevereWeather]). Always plain-voiced, whatever the
 *   tone, and independent of the brief and the rain toggle. A storm warning
 *   replaces the rain heads-up for that storm rather than doubling it.
 * - **UV and wind gusts** — brief lines; their own alerts when the brief is off.
 *
 * With the brief switched off in settings, the separate alerts come back
 * exactly as before — nothing that was configurable has stopped being so.
 *
 * ## One event, one notification
 *
 * Each check decides whether its alert is due, for one widget and one place.
 * Whether it is still news is [AlertLog]'s to say: everything goes out through
 * [tell], so of the radar, the forecast, the met office, the trip to work and a
 * second widget with the same town only the first to speak of something rings,
 * or one that is worth more. Rain rings in the countdown card, where there is
 * one, instead of lying beside it ([tellRain]).
 *
 * All settings are read live from the shared "CapacitorStorage" prefs file
 * (see [CapacitorStorage]); dedupe state lives in [NotifStatePrefs]. Wording
 * follows the app-wide [Tone] and [Lang].
 */
object WeatherNotifier {

    /** The phone the alerts go to: its clock and its notification shade. Tests put a recording here. */
    @Volatile
    internal var system: AlertSystem = AndroidAlertSystem

    private const val CHANNEL_RAIN = "rain_alerts"
    private const val CHANNEL_BRIEF = "morning_brief"
    private const val CHANNEL_EVENING = "evening_preview"
    private const val CHANNEL_TEMP_EXTREME = "temp_extreme_alerts"
    private const val CHANNEL_TEMP_SWING = "temp_swing_alerts"
    private const val CHANNEL_AQI = "aqi_alerts"
    private const val CHANNEL_UV = "uv_alerts"
    private const val CHANNEL_GUST = "gust_alerts"
    private const val CHANNEL_SEVERE = "severe_alerts"

    /**
     * The alerts a place can have, each with a number of its own. A notification's id is `scope * 100 + number`, so two
     * alerts with one number would replace each other in the shade, as the trip to work once could a storm warning.
     */
    internal enum class Slot(val number: Int, val channelId: String) {
        RAIN_SOON(1, CHANNEL_RAIN),
        HIGH(2, CHANNEL_TEMP_EXTREME),
        LOW(3, CHANNEL_TEMP_EXTREME),
        SWING(4, CHANNEL_TEMP_SWING),
        AQI(5, CHANNEL_AQI),
        BRIEF(6, CHANNEL_BRIEF),
        RAIN_STOP(7, CHANNEL_RAIN),
        EVENING(8, CHANNEL_EVENING),
        HAIL(10, CHANNEL_SEVERE),
        STORM(11, CHANNEL_SEVERE),
        WIND(12, CHANNEL_SEVERE),
        HEAT(13, CHANNEL_SEVERE),
        UV(14, CHANNEL_UV),
        GUST(15, CHANNEL_GUST),
        FROST(16, CHANNEL_TEMP_EXTREME),
        HEAT_TOMORROW(17, CHANNEL_TEMP_EXTREME),
        WIND_TOMORROW(18, CHANNEL_GUST),
        COMMUTE_BACK(19, CHANNEL_RAIN),
        STORM_TOMORROW(21, CHANNEL_SEVERE),
        BLACK_ICE(22, CHANNEL_TEMP_EXTREME),
        LAUNDRY(23, CHANNEL_BRIEF),
        FOG(24, CHANNEL_SEVERE),
        POLLEN(25, CHANNEL_AQI),
        RADAR_STORM(26, CHANNEL_SEVERE),
        COMMUTE(27, CHANNEL_RAIN),
        SMOG(28, CHANNEL_AQI),
        RADAR_RAIN(29, CHANNEL_RAIN),

        /** Official warnings take this number and those above it, one each. */
        OFFICIAL(40, CHANNEL_SEVERE);

        fun id(scope: Int): Int = scope * 100 + number
    }

    /** How close a rain window has to be to warn about it: the current hour
     * or the next one, i.e. roughly a 0-2 hour heads-up. */
    private const val RAIN_SOON_HOURS = 1

    /** With 15-minute data: rain this close is a heads-up (the hourly rule's "within the hour", but exact). */
    private const val RAIN_SOON_MINUTES = 30

    /** When rain is expected beyond [RAIN_SOON_MINUTES] but within the nowcast horizon, check again this soon. */
    private const val RAIN_RECHECK_MINUTES = 12L

    /** Official warnings announced at once for one place; the rest wait for the next refresh. */
    private const val MAX_OFFICIAL_NOTIFICATIONS = 3

    /** Local hours a UV alert may go out in: from the morning, until the sun is past its worst. */
    private val UV_ALERT_HOURS = 6..16

    private fun todayIso(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(system.now()))

    private fun clock(): Calendar = Calendar.getInstance().apply { timeInMillis = system.now() }

    private fun hourNow(): Int = clock().get(Calendar.HOUR_OF_DAY)

    /** Creating a channel that exists updates its name and description, so
     * this also relabels them when the language changes. Through the compat classes: Android 7
     * has no channels, and there these calls do nothing instead of crashing. */
    private fun ensureChannels(context: Context, texts: Texts) {
        val nm = NotificationManagerCompat.from(context)
        listOf(
            CHANNEL_RAIN to texts.channelRain,
            CHANNEL_BRIEF to texts.channelBrief,
            CHANNEL_EVENING to texts.channelEvening,
            CHANNEL_TEMP_EXTREME to texts.channelTempExtreme,
            CHANNEL_TEMP_SWING to texts.channelTempSwing,
            CHANNEL_AQI to texts.channelAqi,
            CHANNEL_UV to texts.channelUv,
            CHANNEL_GUST to texts.channelGust,
            CHANNEL_SEVERE to texts.channelSevere,
        ).forEach { (id, label) ->
            // A warning is the one notification that should be allowed to make a sound.
            val importance = if (id == CHANNEL_SEVERE) NotificationManagerCompat.IMPORTANCE_HIGH else NotificationManagerCompat.IMPORTANCE_DEFAULT
            nm.createNotificationChannel(
                NotificationChannelCompat.Builder(id, importance)
                    .setName(label.first)
                    .setDescription(label.second)
                    .build(),
            )
        }
    }

    fun hasPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** Draws [alert] and hands it to the system. The rules reach it through [system]; only samples and tests come here directly. */
    internal fun show(context: Context, alert: Alert) {
        try {
            // Opening a notification opens the app on the city it's about,
            // same as tapping the widget (see MainActivity).
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_CITY_LAT, alert.city.lat)
                putExtra(MainActivity.EXTRA_CITY_LON, alert.city.lon)
                putExtra(MainActivity.EXTRA_CITY_NAME, alert.city.name)
                putExtra(MainActivity.EXTRA_CITY_LIVE, alert.city.isLive)
            }
            val pending = PendingIntent.getActivity(
                context,
                alert.id,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val icon = NotifIcon.forAlert(alert.channelId, alert.id)
            val builder = NotificationCompat.Builder(context, alert.channelId)
                .setSmallIcon(icon ?: R.mipmap.ic_launcher)
                .setContentTitle(alert.title)
                .setContentText(alert.text)
                .setAutoCancel(true)
                .setContentIntent(pending)
                .setPriority(alert.priority)
                .setSilent(alert.quiet)
            if (alert.figure != null && icon != null) {
                // an expanded alert gets a drawn picture of the phenomenon and its figure, with the sentence under it
                builder.setStyle(
                    NotificationCompat.BigPictureStyle()
                        .bigPicture(NotifPicture.render(context, icon, alert.figure))
                        .setSummaryText(alert.expanded ?: alert.text),
                )
            } else if (alert.expanded != null && alert.expanded != alert.text) {
                builder.setStyle(NotificationCompat.BigTextStyle().bigText(alert.expanded))
            }
            NotificationManagerCompat.from(context).notify(alert.id, builder.build())
        } catch (e: SecurityException) {
            // Permission revoked between the areNotificationsEnabled() check and here
            // (or on some OEM skins that fib about it) — never let a notification
            // crash the widget/worker.
        }
    }

    /** Whether any of [news] about [city] has yet to be said. */
    private fun isNews(context: Context, city: WidgetCity, news: List<News>): Boolean =
        AlertLog.load(context).let { log -> news.any { !AlertLog.isOldNews(log, it, city, system.now()) } }

    /**
     * Sends one alert, unless it is old news or its channel is switched off in the system. With the lock on [AlertLog] held,
     * like everything below. Returns whether it went out.
     */
    private fun tell(
        context: Context,
        scope: Int,
        slot: Slot,
        city: WidgetCity,
        news: List<News>,
        text: String,
        title: String = titleFor(city),
        expanded: String? = null,
        priority: Int = NotificationCompat.PRIORITY_DEFAULT,
        figure: String? = null,
        id: Int = slot.id(scope),
        listed: Set<String> = emptySet(),
    ): Boolean {
        if (!isNews(context, city, news) || !system.open(context, slot.channelId)) return false
        send(context, Alert(id, slot.channelId, title, text, city, expanded, priority, figure), news, listed = listed)
        return true
    }

    private fun tell(context: Context, scope: Int, slot: Slot, city: WidgetCity, news: News, text: String, figure: String? = null): Boolean =
        tell(context, scope, slot, city, listOf(news), text, figure = figure)

    /** Posts [alert], takes what it makes out of date out of the shade, and writes down that its [news] has been said. */
    private fun send(
        context: Context, alert: Alert, news: List<News>,
        note: String? = null, tail: String? = null, listed: Set<String> = emptySet(),
    ) {
        val now = system.now()
        val log = AlertLog.load(context)
        val gone = AlertLog.outdatedBy(log, news, alert.city, now, listed)
        // The countdown card goes by itself, when there is nothing left to count to.
        gone.map { it.id }.distinct().filter { it != alert.id && it != LiveNotifications.ID_LIVE_RAIN }.forEach { system.cancel(context, it) }
        system.post(context, alert)
        AlertLog.save(context, AlertLog.after(log, news, alert.city, now, alert.id, gone, note, tail))
    }

    /**
     * Sends an alert about rain. It rings in the countdown card, which is about that same rain
     * ([LiveNotifications.LiveRain]), so there is one entry in the shade and not two. With the card off, swiped away or busy
     * with another place, and for a place no widget [shown] right now shows, it is a notification of its own.
     *
     * [inCard] gives the title and the text there; [note] and [tail] are what the card goes on showing afterwards.
     */
    private fun tellRain(
        context: Context,
        scope: Int,
        slot: Slot,
        city: WidgetCity,
        weather: WeatherApi.WeatherData,
        news: News,
        shown: Boolean,
        text: String,
        inCard: (LiveNotifications.LiveRain.Plan) -> Pair<String, String>,
        note: String? = null,
        tail: String? = null,
        quiet: Boolean = false,
    ) {
        if (!system.open(context, slot.channelId)) return
        fun withTail(line: String) = tail?.let { "$line\n\n$it" }
        val plan = if (shown) LiveNotifications.LiveRain.planFor(context, city, weather) else null
        val alert = if (plan != null) {
            val (title, line) = inCard(plan)
            val channel = if (quiet) LiveNotifications.CHANNEL_LIVE_RAIN else slot.channelId
            Alert(LiveNotifications.ID_LIVE_RAIN, channel, title, line, city, withTail(line), card = plan, quiet = quiet)
        } else {
            Alert(slot.id(scope), slot.channelId, titleFor(city), text, city, withTail(text), quiet = quiet)
        }
        send(context, alert, listOf(news), note, tail)
    }

    private fun titleFor(city: WidgetCity) = "Homebrew Weather — ${city.name}"

    /**
     * The key one place's notification state and ids live under. State used to be
     * keyed by the widget alone, which was fine while a widget had one city; with
     * several, "it was raining" for the place on show must not be mistaken for the
     * same flag of the place you've just switched to. Stable for a place however
     * the list is reordered, and small enough that `scope * 100 + k` stays an Int.
     */
    fun scopeOf(appWidgetId: Int, city: WidgetCity): Int =
        Math.floorMod(appWidgetId * 31 + Places.cacheKey(city).hashCode(), 5_000_000)

    /**
     * Entry point — called once per widget place right after a fresh weather fetch.
     *
     * [criticalOnly] is for the places a widget has but isn't showing: rain, storms
     * and official warnings are worth interrupting for wherever they are, but the
     * morning brief, the temperature and air-quality alerts are about where you
     * are, and a brief for every saved city each morning would be noise.
     */
    fun evaluate(
        context: Context,
        appWidgetId: Int,
        city: WidgetCity,
        weather: WeatherApi.WeatherData,
        criticalOnly: Boolean = false,
    ) {
        if (!system.allowed(context)) return
        val texts = CapacitorStorage.lang(context).texts
        ensureChannels(context, texts)
        val tone = CapacitorStorage.tone(context)
        val scope = scopeOf(appWidgetId, city)
        // Quiet hours hold back everything but rain about to fall, storms and official warnings: those still ring.
        val quiet = CapacitorStorage.quietEnabled(context) &&
            QuietHours.isQuiet(hourNow(), CapacitorStorage.quietFrom(context), CapacitorStorage.quietTo(context))
        // One refresh at a time: two at once would each find the same alert unsaid, and both would send it.
        synchronized(AlertLog) {
            val rain = followWeather(context, city, weather)
            checkSevere(context, scope, city, weather, texts)
            // Before the other rain alerts: that it rains at the time of the trip says more than that it rains.
            if (!criticalOnly && !quiet && CapacitorStorage.commuteEnabled(context)) {
                checkCommute(context, scope, city, weather, texts, CapacitorStorage.commuteWindow(context), back = false)
                if (CapacitorStorage.commuteBackEnabled(context)) {
                    checkCommute(context, scope, city, weather, texts, CapacitorStorage.commuteBackWindow(context), back = true)
                }
            }
            checkRainSoon(context, scope, city, weather, rain, tone, texts, shown = !criticalOnly)
        }
        val radar = CapacitorStorage.radarAlertEnabled(context)
        // The radar's pictures come over the network. Neither a warning nor another refresh waits for them.
        if (radar && (radarRainDue(context, scope) || radarStormDue(context, scope))) {
            RadarBackdrop.refreshBlocking(context, city.lat, city.lon, system.now())
        }
        synchronized(AlertLog) {
            if (radar) checkRadar(context, scope, city, weather, texts, shown = !criticalOnly)
            checkRainStop(context, scope, city, weather, texts, shown = !criticalOnly)
            if (!criticalOnly && !quiet) checkDaily(context, scope, city, weather, tone, texts)
        }
    }

    /** Brings what [AlertLog] knows of the rain and the storms at [city] in step with the new forecast. Returns the rain in sight. */
    private fun followWeather(context: Context, city: WidgetCity, weather: WeatherApi.WeatherData): RainSpell? {
        val now = system.now()
        val rain = AlertTimes.rain(weather, now)
        var log = AlertLog.follow(AlertLog.load(context), city, Topic.STORM, AlertTimes.storm(weather, now), now)
        log = AlertLog.follow(log, city, Topic.RAIN, rain?.news, now)
        AlertLog.save(context, AlertLog.withRainOf(log, city, rain?.news, now))
        return rain
    }

    /** The alerts that come at most once a day, and only for the place on show. */
    private fun checkDaily(context: Context, scope: Int, city: WidgetCity, weather: WeatherApi.WeatherData, tone: Tone, texts: Texts) {
        if (CapacitorStorage.briefEnabled(context)) {
            checkBrief(context, scope, city, weather, tone, texts)
        } else {
            checkHighLow(context, scope, city, weather, tone, texts)
            checkSwing(context, scope, city, weather, tone, texts)
            checkAqi(context, scope, city, weather, tone, texts)
            checkUv(context, scope, city, weather, tone, texts)
            checkGust(context, scope, city, weather, tone, texts)
        }
        if (CapacitorStorage.eveningEnabled(context)) checkEvening(context, scope, city, weather, texts)
        if (CapacitorStorage.frostAlertEnabled(context)) checkFrost(context, scope, city, weather, texts)
        if (CapacitorStorage.heatTomorrowEnabled(context)) checkHeatTomorrow(context, scope, city, weather, texts)
        if (CapacitorStorage.windTomorrowEnabled(context)) checkWindTomorrow(context, scope, city, weather, texts)
        if (CapacitorStorage.stormTomorrowEnabled(context)) checkStormTomorrow(context, scope, city, weather, texts)
        if (CapacitorStorage.blackIceEnabled(context)) checkBlackIce(context, scope, city, weather, texts)
        if (CapacitorStorage.fogAlertEnabled(context)) checkFog(context, scope, city, weather, texts)
        if (CapacitorStorage.pollenAllergens(context) != 0) checkPollenAlert(context, scope, city, weather, texts)
        if (CapacitorStorage.laundryReminderEnabled(context)) checkLaundry(context, scope, city, weather, texts)
        if (CapacitorStorage.smogAlertEnabled(context) && CapacitorStorage.smogEnabled(context)) checkSmog(context, scope, city, weather, texts)
    }

    private fun checkFrost(context: Context, scope: Int, city: WidgetCity, weather: WeatherApi.WeatherData, texts: Texts) {
        val today = todayIso()
        val due = FrostTomorrow.isDue(
            hourNow = hourNow(),
            eveningHour = CapacitorStorage.effectiveEveningHour(context),
            alreadySentToday = NotifStatePrefs.lastFrostDate(context, scope) == today,
            refreshMinutes = CapacitorStorage.refreshIntervalMinutes(context),
        )
        if (!due) return
        val low = FrostTomorrow.lowIfFrost(weather) ?: return
        NotifStatePrefs.setFrostDate(context, scope, today)
        val news = AlertTimes.tomorrow(Topic.COLD, weather, system.now()) { it.temperature < FrostTomorrow.BELOW_C }
        tell(context, scope, Slot.FROST, city, news, texts.frostTomorrow(city.name, low), figure = "$low°")
    }

    private fun checkHeatTomorrow(context: Context, scope: Int, city: WidgetCity, weather: WeatherApi.WeatherData, texts: Texts) {
        val today = todayIso()
        val due = FrostTomorrow.isDue(
            hourNow = hourNow(),
            eveningHour = CapacitorStorage.effectiveEveningHour(context),
            alreadySentToday = NotifStatePrefs.lastHeatDate(context, scope) == today,
            refreshMinutes = CapacitorStorage.refreshIntervalMinutes(context),
        )
        if (!due) return
        val threshold = CapacitorStorage.highThreshold(context)
        val high = HeatTomorrow.highIfHot(weather, threshold) ?: return
        NotifStatePrefs.setHeatDate(context, scope, today)
        val news = AlertTimes.tomorrow(Topic.HEAT, weather, system.now()) { it.temperature >= threshold }
        tell(context, scope, Slot.HEAT_TOMORROW, city, news, texts.heatTomorrow(city.name, high), figure = "$high°")
    }

    /** One warning a day when wet roads are forecast to freeze in the next hours ([BlackIce]). */
    private fun checkBlackIce(context: Context, scope: Int, city: WidgetCity, weather: WeatherApi.WeatherData, texts: Texts) {
        val today = todayIso()
        if (NotifStatePrefs.lastIceDate(context, scope) == today) return
        val hour = BlackIce.risk(weather.hourly) ?: return
        NotifStatePrefs.setIceDate(context, scope, today)
        tell(context, scope, Slot.BLACK_ICE, city, AlertTimes.ice(weather, system.now(), hour), texts.blackIce(city.name, hour), figure = "ICE")
    }

    /** One warning a morning when thick fog is forecast ([FogMorning]). */
    private fun checkFog(context: Context, scope: Int, city: WidgetCity, weather: WeatherApi.WeatherData, texts: Texts) {
        val today = todayIso()
        if (NotifStatePrefs.lastFogDate(context, scope) == today) return
        val w = FogMorning.window(weather.hourly, hourNow()) ?: return
        NotifStatePrefs.setFogDate(context, scope, today)
        tell(context, scope, Slot.FOG, city, AlertTimes.fog(system.now(), w.last), texts.fogMorning(city.name, w.last))
    }

    /** One alert a morning when a pollen kind the user chose is high ([PollenAlert]). */
    private fun checkPollenAlert(context: Context, scope: Int, city: WidgetCity, weather: WeatherApi.WeatherData, texts: Texts) {
        val today = todayIso()
        if (NotifStatePrefs.lastPollenAlertDate(context, scope) == today) return
        if (hourNow() !in LaundryToday.FROM_HOUR..LaundryToday.TO_HOUR) return
        val hit = PollenAlert.top(weather.pollen, CapacitorStorage.pollenAllergens(context)) ?: return
        NotifStatePrefs.setPollenAlertDate(context, scope, today)
        val text = texts.pollenAlert(city.name, texts.pollenName(hit.species), hit.grains, hit.veryHigh)
        tell(context, scope, Slot.POLLEN, city, AlertTimes.today(Topic.POLLEN, system.now()), text)
    }

    /** One reminder a morning when today has a good stretch for drying washing outside ([LaundryToday]). */
    private fun checkLaundry(context: Context, scope: Int, city: WidgetCity, weather: WeatherApi.WeatherData, texts: Texts) {
        val today = todayIso()
        if (NotifStatePrefs.lastLaundryDate(context, scope) == today) return
        val w = LaundryToday.window(weather.hourly, hourNow()) ?: return
        NotifStatePrefs.setLaundryDate(context, scope, today)
        tell(context, scope, Slot.LAUNDRY, city, AlertTimes.today(Topic.LAUNDRY, system.now()), texts.laundryToday(city.name, w.from, w.to))
    }

    private fun checkStormTomorrow(context: Context, scope: Int, city: WidgetCity, weather: WeatherApi.WeatherData, texts: Texts) {
        val today = todayIso()
        val due = FrostTomorrow.isDue(
            hourNow = hourNow(),
            eveningHour = CapacitorStorage.effectiveEveningHour(context),
            alreadySentToday = NotifStatePrefs.lastStormTomorrowDate(context, scope) == today,
            refreshMinutes = CapacitorStorage.refreshIntervalMinutes(context),
        )
        if (!due || !StormTomorrow.expected(weather)) return
        NotifStatePrefs.setStormTomorrowDate(context, scope, today)
        val news = AlertTimes.tomorrow(Topic.STORM, weather, system.now()) { StormTomorrow.isStorm(it.weatherCode) }
        tell(context, scope, Slot.STORM_TOMORROW, city, news, texts.stormTomorrow(city.name), figure = "STORM")
    }

    private fun checkWindTomorrow(context: Context, scope: Int, city: WidgetCity, weather: WeatherApi.WeatherData, texts: Texts) {
        val today = todayIso()
        val due = FrostTomorrow.isDue(
            hourNow = hourNow(),
            eveningHour = CapacitorStorage.effectiveEveningHour(context),
            alreadySentToday = NotifStatePrefs.lastWindTomorrowDate(context, scope) == today,
            refreshMinutes = CapacitorStorage.refreshIntervalMinutes(context),
        )
        if (!due) return
        val threshold = CapacitorStorage.gustThreshold(context)
        val gust = WindTomorrow.gustIfStrong(weather, threshold) ?: return
        NotifStatePrefs.setWindTomorrowDate(context, scope, today)
        val news = AlertTimes.tomorrow(Topic.WIND, weather, system.now()) { it.windGustKmh >= threshold }.copy(gustKmh = gust)
        tell(context, scope, Slot.WIND_TOMORROW, city, news, texts.windTomorrow(city.name, gust), figure = "$gust km/h")
    }

    /** Within this many minutes of the radar's ETA the heads-up is worth sending; further off it is just weather. */
    private const val RADAR_ALERT_WITHIN_MIN = 40
    private const val RADAR_ALERT_COOLDOWN_MS = 90 * 60_000L
    private const val RADAR_STORM_WITHIN_MIN = 60
    private const val RADAR_STORM_COOLDOWN_MS = 3 * 60 * 60_000L

    private fun radarRainDue(context: Context, scope: Int): Boolean =
        system.now() - NotifStatePrefs.lastRadarAlertAt(context, scope) >= RADAR_ALERT_COOLDOWN_MS

    private fun radarStormDue(context: Context, scope: Int): Boolean =
        system.now() - NotifStatePrefs.lastRadarStormAt(context, scope) >= RADAR_STORM_COOLDOWN_MS

    /**
     * A heads-up when the radar's own motion says rain reaches the place soon ([RadarNowcast]), next to the forecast-based one.
     * Off unless chosen; at most one per 90 minutes. It adds a second opinion, so it also fires when the forecast says dry;
     * rain that has been announced already it does not announce again. Reads the pictures [evaluate] has just fetched.
     */
    private fun checkRadar(context: Context, scope: Int, city: WidgetCity, weather: WeatherApi.WeatherData, texts: Texts, shown: Boolean) {
        val now = system.now()
        val rainDue = radarRainDue(context, scope)
        val stormDue = radarStormDue(context, scope)
        if (!rainDue && !stormDue) return
        val (cur, prev) = RadarBackdrop.cachedPair(context, city.lat, city.lon, now) ?: return
        if (prev == null) return
        // a heavy core on its way is the more urgent news, so it is looked at first and says it instead of the plain rain
        if (stormDue) {
            val older = RadarNowcast.heavyOnly(prev.cells)
            val newer = RadarNowcast.heavyOnly(cur.cells)
            val shift = RadarNowcast.shift(older, newer, RadarNowcast.MIN_HEAVY_CELLS)
            val minutes = shift?.let { RadarNowcast.minutesUntilRain(newer, it) }
            if (minutes != null && minutes <= RADAR_STORM_WITHIN_MIN) {
                NotifStatePrefs.setRadarStormAt(context, scope, now)
                NotifStatePrefs.setRadarAlertAt(context, scope, now)
                tell(
                    context, scope, Slot.RADAR_STORM, city, AlertTimes.radar(minutes, storm = true, now),
                    texts.radarStorm(city.name, minutes.coerceAtLeast(10)),
                )
                return
            }
        }
        if (!rainDue) return
        val shift = RadarNowcast.shift(prev.cells, cur.cells) ?: return
        val minutes = RadarNowcast.minutesUntilRain(cur.cells, shift) ?: return
        if (minutes > RADAR_ALERT_WITHIN_MIN) return
        NotifStatePrefs.setRadarAlertAt(context, scope, now)
        val news = AlertTimes.radar(minutes, storm = false, now)
        if (!isNews(context, city, listOf(news))) return
        val text = texts.radarSoon(city.name, minutes.coerceAtLeast(10))
        tellRain(context, scope, Slot.RADAR_RAIN, city, weather, news, shown, text, { LiveNotifications.LiveRain.title(it, texts) to text })
    }

    /** Once a day, when the nearest station calls the air bad in the heating season ([Smog.alertDue]). */
    private fun checkSmog(
        context: Context,
        scope: Int,
        city: WidgetCity,
        weather: WeatherApi.WeatherData,
        texts: Texts,
    ) {
        val today = todayIso()
        val reading = weather.smog
        if (!Smog.alertDue(reading, clock().get(Calendar.MONTH) + 1, NotifStatePrefs.lastSmogDate(context, scope) == today, CapacitorStorage.smogAlertLevel(context))) return
        NotifStatePrefs.setSmogDate(context, scope, today)
        tell(context, scope, Slot.SMOG, city, AlertTimes.today(Topic.AIR, system.now()), texts.smogAlert(city.name, reading!!.level, reading.place))
    }

    /**
     * One warning a day per trip, in the 90 minutes before it starts, if the trip is wet ([CommuteAlert]). The way back
     * ([back]) is its own trip with its own once-a-day mark and notification, so the morning warning never hides it.
     *
     * When that rain has only just been announced, the trip does not ring for it again: the entry already in the shade
     * quietly says which trip it is about.
     */
    private fun checkCommute(
        context: Context,
        scope: Int,
        city: WidgetCity,
        weather: WeatherApi.WeatherData,
        texts: Texts,
        window: CommuteWindow,
        back: Boolean,
    ) {
        val today = todayIso()
        val last = if (back) NotifStatePrefs.lastCommuteBackDate(context, scope) else NotifStatePrefs.lastCommuteDate(context, scope)
        if (last == today) return
        val now = clock()
        val alert = CommuteAlert.evaluate(
            window, weather.hourly,
            now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE), now.get(Calendar.DAY_OF_WEEK) - 1,
        ) ?: return
        if (back) NotifStatePrefs.setCommuteBackDate(context, scope, today) else NotifStatePrefs.setCommuteDate(context, scope, today)
        val news = AlertTimes.trip(alert, system.now())
        val rings = isNews(context, city, listOf(news))
        if (!rings && !AlertLog.canJoin(AlertLog.load(context), news, city)) return
        val text = texts.commuteAlert(alert.kind, alert.from, alert.to)
        tellRain(
            context, scope, if (back) Slot.COMMUTE_BACK else Slot.COMMUTE, city, weather, news, shown = true, text,
            inCard = { text to "${LiveNotifications.LiveRain.title(it, texts)} · ${LiveNotifications.LiveRain.body(it, texts)}" },
            note = texts.onTrip(alert.from, alert.to), quiet = !rings,
        )
    }

    /**
     * Whether rain (or a storm) is imminent or already falling — the state the
     * rain heads-up is edge-triggered on.
     *
     * With 15-minute data the nowcast decides, by amounts: rain within
     * [RAIN_SOON_MINUTES], or falling now, and at least [RainNowcast.NOTIFY_MIN_MM]
     * in that spell, so a few drops never ring. Without it (an old cache, a place
     * the 15-minute model doesn't cover) the hourly window does, as before.
     */
    private fun rainImminent(weather: WeatherApi.WeatherData, nowMillis: Long): Boolean {
        val nowcast = RainNowcast.forWeather(weather, nowMillis)
        if (nowcast != null) {
            if (nowcast.totalMm < RainNowcast.NOTIFY_MIN_MM) return false
            return nowcast.ongoing || (nowcast.startsInMinutes ?: Int.MAX_VALUE) <= RAIN_SOON_MINUTES
        }
        return RainWindow.find(weather.hourly, weather.currentWeatherCode)
            ?.let { it.startsInHours <= RAIN_SOON_HOURS } == true
    }

    /**
     * Rain or a storm about to start — or already falling.
     *
     * Edge-triggered on "not imminent" -> "imminent", tracked in the same
     * per-place flag the old "it started raining" alert used. That's what
     * makes one rain spell produce one notification: a window that is
     * *ongoing* gets a new start time every hour it keeps raining, so keying
     * on the window itself would re-alert hourly for as long as it rains.
     *
     * A storm that has been warned about does not get a rain heads-up as well
     * (see [AlertLog]); one that has not, still does.
     */
    private fun checkRainSoon(
        context: Context,
        scope: Int,
        city: WidgetCity,
        weather: WeatherApi.WeatherData,
        rain: RainSpell?,
        tone: Tone,
        texts: Texts,
        shown: Boolean,
    ) {
        val now = system.now()
        val imminent = rainImminent(weather, now)
        // Rain close but not yet close enough to announce: look again soon, rather
        // than after the next scheduled refresh (up to half an hour away).
        if (CapacitorStorage.rainEnabled(context) && !imminent) {
            val starts = RainNowcast.forWeather(weather, now)?.startsInMinutes
            if (starts != null && starts > RAIN_SOON_MINUTES) system.lookAgain(context, RAIN_RECHECK_MINUTES)
        }
        val was = NotifStatePrefs.wasRaining(context, scope)
        NotifStatePrefs.setWasRaining(context, scope, imminent)
        if (!CapacitorStorage.rainEnabled(context) || !imminent || was || rain == null) return
        if (!isNews(context, city, listOf(rain.news))) return

        val nowcast = RainNowcast.forWeather(weather, now)
        val hourly = RainWindow.find(weather.hourly, weather.currentWeatherCode)
        val text = when {
            nowcast != null -> nowcastText(city, rain.kind, nowcast, texts)
            hourly != null -> "${city.name}: ${RainWindow.long(hourly, texts)}"
            else -> return
        }
        tellRain(
            context, scope, Slot.RAIN_SOON, city, weather, rain.news, shown, text,
            inCard = { LiveNotifications.LiveRain.title(it, texts) to LiveNotifications.LiveRain.body(it, texts) },
            tail = rainTail(rain.kind, tone, texts),
        )
    }

    /** "Wrocław: deszcz za ok. 10 min, 1,2 mm łącznie" — the by-the-minute heads-up. */
    private fun nowcastText(city: WidgetCity, kind: RainWindow.Kind, nowcast: RainNowcast.Result, texts: Texts): String {
        val lead = if (nowcast.ongoing) {
            texts.nowcastOngoing(kind, nowcast.endsInMinutes?.let(RainNowcast::roundForSpeech))
        } else {
            texts.nowcastStart(kind, RainNowcast.roundForSpeech(nowcast.startsInMinutes ?: 0))
        }
        val amount = if (nowcast.totalMm >= RainWindow.MIN_SHOWN_MM) ", ${texts.rainTotal(nowcast.totalMm)}" else ""
        return "${city.name}: $lead$amount"
    }

    /** The tone's closing line under an expanded rain alert, if it has one. */
    private fun rainTail(kind: RainWindow.Kind, tone: Tone, texts: Texts): String? =
        if (tone == Tone.RUDE) RudeNotifications.rainTail(kind == RainWindow.Kind.THUNDER, lang = texts.lang) else null

    /**
     * It's been raining for a while and is about to stop ([RainStop]).
     * Once per spell: the spell's start is remembered while it rains, and the
     * "sent" flag clears when it stops.
     */
    private fun checkRainStop(
        context: Context,
        scope: Int,
        city: WidgetCity,
        weather: WeatherApi.WeatherData,
        texts: Texts,
        shown: Boolean,
    ) {
        val now = system.now()
        val window = RainWindow.find(weather.hourly, weather.currentWeatherCode)
        val raining = window?.ongoing == true
        if (!raining) {
            NotifStatePrefs.setRainingSince(context, scope, 0L)
            NotifStatePrefs.setStopSent(context, scope, false)
            return
        }
        var since = NotifStatePrefs.rainingSince(context, scope)
        if (since == 0L) {
            since = now
            NotifStatePrefs.setRainingSince(context, scope, now)
        }
        val hours = ((now - since) / 3_600_000L).toInt()
        if (!CapacitorStorage.rainEnabled(context) || NotifStatePrefs.stopSent(context, scope)) return
        if (!RainStop.isDue(window, hours)) return
        NotifStatePrefs.setStopSent(context, scope, true)
        val end = window?.end ?: return
        val news = AlertTimes.rainEnds(weather, now, window.endsInHours ?: return)
        if (!isNews(context, city, listOf(news))) return
        val sentence = texts.rainStop(window.kind, end)
        tellRain(
            context, scope, Slot.RAIN_STOP, city, weather, news, shown, "${city.name}: $sentence",
            inCard = { plan ->
                val title = if (plan.minutes != null) LiveNotifications.LiveRain.title(plan, texts) else sentence.replaceFirstChar(Char::uppercaseChar)
                title to LiveNotifications.LiveRain.body(plan, texts)
            },
        )
    }

    private fun thresholds(context: Context) = MorningBrief.Thresholds(
        highEnabled = CapacitorStorage.highEnabled(context),
        highThreshold = CapacitorStorage.highThreshold(context),
        lowEnabled = CapacitorStorage.lowEnabled(context),
        lowThreshold = CapacitorStorage.lowThreshold(context),
        swingEnabled = CapacitorStorage.swingEnabled(context),
        swingThreshold = CapacitorStorage.swingThreshold(context),
        aqiEnabled = CapacitorStorage.aqiEnabled(context),
        aqiThreshold = CapacitorStorage.aqiThreshold(context),
        uvEnabled = CapacitorStorage.uvEnabled(context),
        uvThreshold = CapacitorStorage.uvThreshold(context),
        gustEnabled = CapacitorStorage.gustEnabled(context),
        gustThreshold = CapacitorStorage.gustThreshold(context),
        pollenEnabled = CapacitorStorage.pollenEnabled(context),
    )

    private fun composeBrief(
        city: WidgetCity,
        weather: WeatherApi.WeatherData,
        tone: Tone,
        texts: Texts,
        context: Context,
        told: MorningBrief.Told = MorningBrief.Told.NOTHING,
    ): MorningBrief.Brief? {
        val seed = (system.now() / (60 * 60 * 1000L)).toInt()
        val tail = when (tone) {
            Tone.RUDE -> RudeNotifications.briefTail(seed, texts.lang)
            Tone.SIGMA -> Jokes.pick(tone, texts.lang, Wmo.wmoToKind(weather.daily.firstOrNull()?.weatherCode ?: 0), false, seed)
            Tone.CLEAN -> null
        }
        return MorningBrief.compose(
            cityName = city.name,
            weather = weather,
            thresholds = thresholds(context),
            aqiLabel = texts::aqiLabel,
            tail = tail,
            texts = texts,
            told = told,
        )
    }

    /** What of today's weather an alert of its own has only just said, so the brief need not say it again. */
    private fun justTold(context: Context, city: WidgetCity, weather: WeatherApi.WeatherData): MorningBrief.Told {
        val now = system.now()
        val log = AlertLog.load(context)
        fun fresh(news: News) = AlertLog.isFresh(log, news, city, now)
        val gust = CapacitorStorage.gustThreshold(context)
        val high = CapacitorStorage.highThreshold(context)
        return MorningBrief.Told(
            rain = RainWindow.today(weather.hourly, weather.currentWeatherCode)?.let { fresh(AlertTimes.window(it, weather, now)) } == true,
            wind = fresh(AlertTimes.today(Topic.WIND, weather, now) { it.windGustKmh >= gust }),
            heat = fresh(AlertTimes.today(Topic.HEAT, weather, now) { it.temperature >= high }),
            official = log.filter { now - it.at <= AlertLog.RECENT_MS && AlertLog.samePlace(it.place, city) }.mapNotNull { it.news.key }.toSet(),
        )
    }

    private fun checkBrief(
        context: Context,
        scope: Int,
        city: WidgetCity,
        weather: WeatherApi.WeatherData,
        tone: Tone,
        texts: Texts,
    ) {
        val today = todayIso()
        val due = MorningBrief.isDue(
            hourNow = hourNow(),
            briefHour = CapacitorStorage.briefHour(context),
            alreadySentToday = NotifStatePrefs.lastBriefDate(context, scope) == today,
            refreshMinutes = CapacitorStorage.refreshIntervalMinutes(context),
        )
        if (!due) return
        val brief = composeBrief(city, weather, tone, texts, context, justTold(context, city, weather)) ?: return
        NotifStatePrefs.setBriefDate(context, scope, today)
        tell(context, scope, Slot.BRIEF, city, listOf(AlertTimes.today(Topic.BRIEF, system.now())), brief.summary, brief.title, brief.full)
    }

    private fun checkEvening(
        context: Context,
        scope: Int,
        city: WidgetCity,
        weather: WeatherApi.WeatherData,
        texts: Texts,
    ) {
        val today = todayIso()
        val due = EveningPreview.isDue(
            hourNow = hourNow(),
            eveningHour = CapacitorStorage.effectiveEveningHour(context),
            alreadySentToday = NotifStatePrefs.lastEveningDate(context, scope) == today,
            refreshMinutes = CapacitorStorage.refreshIntervalMinutes(context),
        )
        if (!due) return
        val preview = EveningPreview.compose(city.name, weather, texts, CapacitorStorage.activity(context)) ?: return
        NotifStatePrefs.setEveningDate(context, scope, today)
        tell(context, scope, Slot.EVENING, city, listOf(AlertTimes.today(Topic.EVENING, system.now())), preview.summary, preview.title, preview.full)
    }

    /**
     * Posts one sample of a single alert kind ("frost", "heat", "wind", "storm", "ice", "laundry", "commute-back") for a
     * made-up Wrocław, the same way the real check would: same text, icon and picture. For looking at them on a device;
     * the debug preview activity calls it. Returns false for an unknown kind or without notification permission.
     */
    fun sendSample(context: Context, kind: String): Boolean {
        if (!hasPermission(context)) return false
        val texts = CapacitorStorage.lang(context).texts
        ensureChannels(context, texts)
        val city = WidgetCity(51.1079, 17.0385, "Wrocław")
        fun sample(slot: Slot, text: String, figure: String? = null) =
            show(context, Alert(slot.id(TEST_ID_BASE), slot.channelId, "[sample] " + titleFor(city), text, city, figure = figure))
        when (kind) {
            "frost" -> sample(Slot.FROST, texts.frostTomorrow(city.name, -3), "-3°")
            "heat" -> sample(Slot.HEAT_TOMORROW, texts.heatTomorrow(city.name, 34), "34°")
            "wind" -> sample(Slot.WIND_TOMORROW, texts.windTomorrow(city.name, 68), "68 km/h")
            "storm" -> sample(Slot.STORM_TOMORROW, texts.stormTomorrow(city.name), "STORM")
            "ice" -> sample(Slot.BLACK_ICE, texts.blackIce(city.name, 19), "ICE")
            "laundry" -> sample(Slot.LAUNDRY, texts.laundryToday(city.name, 10, 15))
            "radar-storm" -> sample(Slot.RADAR_STORM, texts.radarStorm(city.name, 40), "STORM")
            "fog" -> sample(Slot.FOG, texts.fogMorning(city.name, 9))
            "pollen" -> sample(Slot.POLLEN, texts.pollenAlert(city.name, texts.pollenName(Pollen.Species.BIRCH), 240, false))
            "commute-back" -> sample(Slot.COMMUTE_BACK, texts.commuteAlert(CommuteAlert.Kind.RAIN, 16, 18))
            else -> return false
        }
        return true
    }

    /**
     * Sends one of each kind — rain heads-up, morning brief, evening preview —
     * right now, built from real data for [city], each titled "[test]". For
     * the "send test notifications" button in the app's settings, so what the
     * notifications look like can be checked without waiting for 7am or rain.
     * Returns how many were posted; 0 without notification permission.
     */
    fun sendTest(context: Context, city: WidgetCity, weather: WeatherApi.WeatherData): Int {
        if (!hasPermission(context)) return 0
        val lang = CapacitorStorage.lang(context)
        val texts = lang.texts
        ensureChannels(context, texts)
        val tone = CapacitorStorage.tone(context)
        var sent = 0
        fun post(slot: Slot, text: String, title: String = titleFor(city), expanded: String? = null, priority: Int = NotificationCompat.PRIORITY_DEFAULT) {
            show(context, Alert(slot.id(TEST_ID_BASE), slot.channelId, title, text, city, expanded, priority))
            sent++
        }

        val window = RainWindow.find(weather.hourly, weather.currentWeatherCode)
        if (window != null) {
            val text = "${texts.testPrefix}${city.name}: ${RainWindow.long(window, texts)}"
            post(Slot.RAIN_SOON, text, expanded = rainTail(window.kind, tone, texts)?.let { "$text\n\n$it" })
        } else {
            post(Slot.RAIN_SOON, "${texts.testPrefix}${city.name}: ${texts.testNoRain}")
        }
        composeBrief(city, weather, tone, texts, context)?.let { post(Slot.BRIEF, it.summary, texts.testPrefix + it.title, it.full) }
        EveningPreview.compose(city.name, weather, texts)?.let { post(Slot.EVENING, it.summary, texts.testPrefix + it.title) }
        // A real warning if there is one, otherwise a sample storm — either way
        // titled "[test]", so nobody mistakes the sample for a forecast.
        val warning = SevereWeather.find(weather).firstOrNull() ?: SevereWeather.Warning(SevereWeather.Kind.STORM, 1)
        post(
            Slot.HAIL, texts.severeText(city.name, warning), texts.testPrefix + texts.severeTitle(warning.kind),
            priority = NotificationCompat.PRIORITY_HIGH,
        )
        return sent
    }

    /** Notification id base for test sends — no real widget id is this large. */
    private const val TEST_ID_BASE = 9_999_990

    /**
     * Storm, hail, violent gusts or extreme heat — derived from the forecast (see
     * [SevereWeather]) — and, in Poland, the official IMGW warnings for the
     * county. Edge-triggered per kind — one storm is one warning, and a later,
     * separate one warns again — except heat, which stays true all day and is
     * therefore capped at one a day.
     *
     * An official warning for the same hazard at the same time speaks for the
     * derived one, and takes its place in the shade when it comes later: the
     * derived flag is still tracked, but only one notification stays about a
     * storm. A storm's own gusts are part of its warning, not a second one.
     * Deliberately outside the tone and the brief: plain-voiced whatever the
     * tone, and sent on the refresh that sees it, not at 7am.
     */
    private fun checkSevere(
        context: Context,
        scope: Int,
        city: WidgetCity,
        weather: WeatherApi.WeatherData,
        texts: Texts,
    ) {
        val enabled = CapacitorStorage.severeEnabled(context)
        checkOfficial(context, scope, city, weather, texts, enabled)
        val now = system.now()
        val found = SevereWeather.find(weather).associateBy { it.kind }
        val due = SevereWeather.Kind.entries.filter { kind ->
            val wasActive = NotifStatePrefs.severeActive(context, scope, kind)
            NotifStatePrefs.setSevereActive(context, scope, kind, kind in found)
            kind in found && !wasActive
        }
        if (!enabled) return
        val gusts = found[SevereWeather.Kind.WIND]
        val gustNews = gusts?.let { AlertTimes.warning(it, weather, now) }.orEmpty()
        for (kind in due) {
            val warning = found.getValue(kind)
            var news = AlertTimes.warning(warning, weather, now)
            if (!isNews(context, city, news)) continue
            if (kind == SevereWeather.Kind.HEAT) {
                val today = todayIso()
                if (NotifStatePrefs.lastHeatWarningDate(context, scope) == today) continue
                NotifStatePrefs.setHeatWarningDate(context, scope, today)
            }
            var text = texts.severeText(city.name, warning)
            if (news.first().topic == Topic.STORM && gusts != null && gustNews.any { it.meets(news.first(), slackMs = 0L) }) {
                news = news + gustNews
                text += " " + texts.briefGusts(gusts.peak).replaceFirstChar(Char::uppercaseChar) + "."
            }
            tell(
                context, scope, Slot.valueOf(kind.name), city, news, text, texts.severeTitle(kind),
                priority = NotificationCompat.PRIORITY_HIGH,
            )
        }
    }

    /** Each official warning is announced once, by its id; the seen set is trimmed to what the feed still lists. */
    private fun checkOfficial(
        context: Context,
        scope: Int,
        city: WidgetCity,
        weather: WeatherApi.WeatherData,
        texts: Texts,
        enabled: Boolean,
    ) {
        val seen = NotifStatePrefs.officialSeen(context, scope)
        val listed = weather.official.map { ImgwWarnings.keyOf(it) }.toSet()
        val keep = seen.intersect(listed).toMutableSet()
        if (enabled) {
            weather.official.filter { ImgwWarnings.keyOf(it) !in seen }.take(MAX_OFFICIAL_NOTIFICATIONS).forEach { w ->
                val used = AlertLog.load(context).map { it.id }.toSet()
                val first = Slot.OFFICIAL.id(scope)
                tell(
                    context, scope, Slot.OFFICIAL, city, AlertTimes.official(w, weather, system.now()),
                    "${city.name}: ${officialSummary(w, texts)}", texts.officialTitle(w.event, w.degree),
                    priority = NotificationCompat.PRIORITY_HIGH,
                    id = (first until scope * 100 + 100).firstOrNull { it !in used } ?: first, listed = listed,
                )
                keep += ImgwWarnings.keyOf(w)
            }
        }
        NotifStatePrefs.setOfficialSeen(context, scope, keep)
    }

    /** The warning's first sentence (at most ~140 characters) and when it applies. */
    internal fun officialSummary(w: WeatherApi.OfficialWarning, texts: Texts): String {
        val text = w.text.replace(Regex("""\s+"""), " ").trim()
        val firstSentence = Regex("""^(.+?[.!?])(\s|$)""").find(text)?.groupValues?.get(1) ?: text
        val cut = if (firstSentence.length > 140) firstSentence.take(137).trimEnd() + "…" else firstSentence
        return "$cut (${texts.officialValidity(w.from, w.to)})"
    }

    /**
     * Brings the edge-triggered state (rain heads-up, severe warnings, which
     * official warnings were seen) in line with [weather] *without* sending
     * anything. Used when the user switches a widget to another place: what that
     * place's forecast says is already on the widget in front of them, and the
     * next scheduled refresh must not announce it a second time as if it had
     * just appeared.
     *
     * That goes for this widget only. Nothing has been said, so [AlertLog] is not told.
     */
    fun primeState(context: Context, appWidgetId: Int, city: WidgetCity, weather: WeatherApi.WeatherData) {
        val scope = scopeOf(appWidgetId, city)
        synchronized(AlertLog) {
            NotifStatePrefs.setWasRaining(context, scope, rainImminent(weather, system.now()))
            val found = SevereWeather.find(weather).associateBy { it.kind }
            for (kind in SevereWeather.Kind.entries) {
                NotifStatePrefs.setSevereActive(context, scope, kind, found[kind] != null)
            }
            NotifStatePrefs.setOfficialSeen(context, scope, weather.official.map { ImgwWarnings.keyOf(it) }.toSet())
        }
    }

    private fun localHour(weather: WeatherApi.WeatherData): Int =
        weather.hourly.firstOrNull()?.time?.substringAfter('T', "")?.take(2)?.toIntOrNull()
            ?: hourNow()

    /** UV alert (brief off): today's peak at or over the threshold, once a day,
     * and only while there's a sun to protect yourself from. */
    private fun checkUv(
        context: Context,
        scope: Int,
        city: WidgetCity,
        weather: WeatherApi.WeatherData,
        tone: Tone,
        texts: Texts,
    ) {
        if (!CapacitorStorage.uvEnabled(context)) return
        val uv = weather.daily.firstOrNull()?.uvIndexMax ?: return
        if (uv.isNaN() || uv < CapacitorStorage.uvThreshold(context)) return
        if (localHour(weather) !in UV_ALERT_HOURS) return
        val today = todayIso()
        if (NotifStatePrefs.lastUvNotifiedDate(context, scope) == today) return
        NotifStatePrefs.setUvNotifiedDate(context, scope, today)

        val index = uv.roundToInt()
        val text = if (tone == Tone.RUDE) RudeNotifications.uv(city.name, index, lang = texts.lang) else texts.uvAlert(city.name, index)
        tell(context, scope, Slot.UV, city, AlertTimes.today(Topic.UV, system.now()), text)
    }

    /** Gust alert (brief off): today's strongest gust at or over the threshold, once a day. */
    private fun checkGust(
        context: Context,
        scope: Int,
        city: WidgetCity,
        weather: WeatherApi.WeatherData,
        tone: Tone,
        texts: Texts,
    ) {
        if (!CapacitorStorage.gustEnabled(context)) return
        val gust = weather.daily.firstOrNull()?.windGustMaxKmh ?: return
        val threshold = CapacitorStorage.gustThreshold(context)
        if (gust.isNaN() || gust < threshold) return
        val today = todayIso()
        if (NotifStatePrefs.lastGustNotifiedDate(context, scope) == today) return
        NotifStatePrefs.setGustNotifiedDate(context, scope, today)

        val kmh = gust.roundToInt()
        val text = if (tone == Tone.RUDE) RudeNotifications.gust(city.name, kmh, lang = texts.lang) else texts.gustAlert(city.name, kmh)
        val news = AlertTimes.today(Topic.WIND, weather, system.now()) { it.windGustKmh >= threshold }.copy(gustKmh = kmh)
        tell(context, scope, Slot.GUST, city, news, text)
    }

    // -------------------------------------------------------------------------
    // Separate threshold alerts — only when the morning brief is switched off.
    // Unchanged in behaviour from before the brief existed.
    // -------------------------------------------------------------------------

    private fun checkHighLow(
        context: Context,
        scope: Int,
        city: WidgetCity,
        weather: WeatherApi.WeatherData,
        tone: Tone,
        texts: Texts,
    ) {
        val temp = weather.currentTemperature
        if (temp.isNaN()) return
        val today = todayIso()
        val t = temp.roundToInt()

        if (CapacitorStorage.highEnabled(context)) {
            val threshold = CapacitorStorage.highThreshold(context)
            if (temp >= threshold && NotifStatePrefs.lastHighNotifiedDate(context, scope) != today) {
                NotifStatePrefs.setHighNotifiedDate(context, scope, today)
                val text = if (tone == Tone.RUDE) RudeNotifications.highTemp(city.name, t, lang = texts.lang) else texts.highTemp(city.name, t)
                tell(context, scope, Slot.HIGH, city, AlertTimes.today(Topic.HEAT, weather, system.now()) { it.temperature >= threshold }, text)
            }
        }

        if (CapacitorStorage.lowEnabled(context)) {
            val threshold = CapacitorStorage.lowThreshold(context)
            if (temp <= threshold && NotifStatePrefs.lastLowNotifiedDate(context, scope) != today) {
                NotifStatePrefs.setLowNotifiedDate(context, scope, today)
                val text = if (tone == Tone.RUDE) RudeNotifications.lowTemp(city.name, t, lang = texts.lang) else texts.lowTemp(city.name, t)
                tell(context, scope, Slot.LOW, city, AlertTimes.today(Topic.COLD, weather, system.now()) { it.temperature <= threshold }, text)
            }
        }
    }

    private fun checkSwing(
        context: Context,
        scope: Int,
        city: WidgetCity,
        weather: WeatherApi.WeatherData,
        tone: Tone,
        texts: Texts,
    ) {
        if (!CapacitorStorage.swingEnabled(context)) return
        val today = weather.daily.getOrNull(0) ?: return
        val tomorrow = weather.daily.getOrNull(1) ?: return

        val delta = tomorrow.tempMax - today.tempMax
        val threshold = CapacitorStorage.swingThreshold(context)
        if (abs(delta) < threshold) return

        val isoDate = todayIso()
        if (NotifStatePrefs.lastSwingNotifiedDate(context, scope) == isoDate) return
        NotifStatePrefs.setSwingNotifiedDate(context, scope, isoDate)

        val todayMax = today.tempMax.roundToInt()
        val tomorrowMax = tomorrow.tempMax.roundToInt()
        val text = if (tone == Tone.RUDE) {
            RudeNotifications.swing(city.name, todayMax, tomorrowMax, warming = delta > 0, lang = texts.lang)
        } else {
            texts.swing(city.name, todayMax, tomorrowMax, warming = delta > 0)
        }
        tell(context, scope, Slot.SWING, city, AlertTimes.today(Topic.SWING, system.now()), text)
    }

    /** Once-per-day-per-widget alert when the current US AQI reading meets or
     * exceeds the configured threshold. Skips entirely when this refresh's AQI
     * is unknown ([WeatherApi.WeatherData.usAqi] < 0, e.g. a failed AQ fetch
     * this cycle) — never notifies on missing data. */
    private fun checkAqi(
        context: Context,
        scope: Int,
        city: WidgetCity,
        weather: WeatherApi.WeatherData,
        tone: Tone,
        texts: Texts,
    ) {
        if (!CapacitorStorage.aqiEnabled(context)) return
        val aqi = weather.usAqi
        if (aqi < 0) return

        val threshold = CapacitorStorage.aqiThreshold(context)
        if (aqi < threshold) return

        val today = todayIso()
        if (NotifStatePrefs.lastAqiNotifiedDate(context, scope) == today) return
        NotifStatePrefs.setAqiNotifiedDate(context, scope, today)

        val label = texts.aqiLabel(aqi)
        val text = if (tone == Tone.RUDE) {
            RudeNotifications.aqi(city.name, aqi, label, lang = texts.lang)
        } else {
            texts.aqiAlert(city.name, aqi, label)
        }
        tell(context, scope, Slot.AQI, city, AlertTimes.today(Topic.AIR, system.now()), text)
    }
}
