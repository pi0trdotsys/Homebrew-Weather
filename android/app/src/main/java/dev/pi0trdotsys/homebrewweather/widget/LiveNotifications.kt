package dev.pi0trdotsys.homebrewweather.widget

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.drawable.IconCompat
import dev.pi0trdotsys.homebrewweather.MainActivity
import dev.pi0trdotsys.homebrewweather.R
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Two ongoing notifications the user can switch on:
 *
 * - [StatusBarTemperature]: the current temperature as a small number in the status bar,
 *   drawn in the pixel font. Off by default (it is permanent).
 * - [LiveRain]: a countdown to the rain — "Rain in about 10 min", ticking down by itself — shown
 *   from the hour before rain starts until it has stopped. On Android 16 and newer it is a
 *   "live update" that gets a chip in the status bar. On by default: it only exists while rain
 *   is near.
 *
 * Both are refreshed from the places the app already has to run (the periodic worker and each
 * widget render), never from a service of their own, and both are silent. The rain alerts, which
 * are not, ring in the rain card when it is up ([WeatherNotifier]), so that one rain is one entry.
 */
object LiveNotifications {

    private const val TAG = "LiveNotifications"
    private const val CHANNEL_STATUS = "status_temperature"
    internal const val CHANNEL_LIVE_RAIN = "live_rain"

    /** Well above the ids [WeatherNotifier] hands out (its scoped ids stay below 500 million). */
    const val ID_STATUS = 900_000_001
    const val ID_LIVE_RAIN = 900_000_002

    @Volatile
    private var lastRecheckScheduled = 0L

    /** Both depend on the same cached forecasts, so one call brings both up to date. Not for the main thread. */
    fun refresh(context: Context) {
        try {
            StatusBarTemperature.refresh(context)
        } catch (e: Exception) {
            Log.w(TAG, "status bar temperature failed", e)
        }
        try {
            LiveRain.refresh(context)
        } catch (e: Exception) {
            Log.w(TAG, "rain countdown failed", e)
        }
        // While rain is near, look again soon: the countdown is only as good as its forecast. (Once per
        // few minutes at most: every widget's render comes through here.)
        val now = System.currentTimeMillis()
        if (LiveRain.active(context) && now - lastRecheckScheduled > LiveRain.RECHECK_MINUTES * 30_000L) {
            lastRecheckScheduled = now
            WeatherWorker.scheduleLiveRecheck(context, LiveRain.RECHECK_MINUTES)
        }
    }

    internal fun ensureChannels(context: Context, texts: Texts) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        listOf(CHANNEL_STATUS to texts.channelStatusTemperature, CHANNEL_LIVE_RAIN to texts.channelLiveRain).forEach { (id, label) ->
            // Default importance, but with no sound, vibration or light: that is what puts the small icon in the
            // status bar. A low-importance ("silent") notification is kept out of it by recent Android versions,
            // and the whole point of these two is to be seen there.
            nm.createNotificationChannel(
                NotificationChannel(id, label.first, NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = label.second
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                    enableLights(false)
                },
            )
        }
    }

    private fun openApp(context: Context, city: WidgetCity?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (city != null) {
                putExtra(MainActivity.EXTRA_CITY_LAT, city.lat)
                putExtra(MainActivity.EXTRA_CITY_LON, city.lon)
                putExtra(MainActivity.EXTRA_CITY_NAME, city.name)
                putExtra(MainActivity.EXTRA_CITY_LIVE, city.isLive)
            }
        }
        return PendingIntent.getActivity(context, 7_100 + (if (city == null) 0 else 1), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** A place and the forecast we hold for it, as the notifications see them. */
    data class Source(val city: WidgetCity, val weather: WeatherApi.WeatherData, val fetchedAtMillis: Long)

    /**
     * Debug-only seam, like [WeatherWidgetProvider.debugForceOfflineCache]: when set, these are the
     * places the notifications see instead of the widgets' caches, so the notifications can be checked on
     * an emulator with a made-up forecast (see src/debug DebugLiveReceiver). Always null in a release build.
     */
    @Volatile
    var debugSources: List<Source>? = null

    /** The places the widgets show, with the forecast each has cached (the first of each widget's places that has one). */
    internal fun widgetSources(context: Context): List<Source> =
        debugSources ?: WeatherWidgetProvider.allWidgetIds(context).toList().mapNotNull { id ->
            val city = WidgetPrefs.getCity(context, id) ?: return@mapNotNull null
            val weather = WidgetPrefs.getCachedWeather(context, id, city) ?: return@mapNotNull null
            Source(city, weather, WidgetPrefs.getCachedWeatherUpdatedAt(context, id, city))
        }

    private fun post(context: Context, id: Int, builder: NotificationCompat.Builder) {
        if (!WeatherNotifier.hasPermission(context)) return
        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (e: SecurityException) {
            // permission revoked between the check and the call
        }
    }

    private fun cancel(context: Context, id: Int) {
        try {
            NotificationManagerCompat.from(context).cancel(id)
        } catch (e: Exception) {
            // nothing to cancel
        }
    }

    // ---------------------------------------------------------------- the temperature in the status bar

    object StatusBarTemperature {

        fun enabled(context: Context): Boolean = CapacitorStorage.statusBarTempEnabled(context)

        /** The number the status bar icon shows: whole degrees, no unit (there is no room for one). */
        fun iconText(celsius: Double): String =
            if (celsius.isNaN()) "--" else "${Math.round(celsius)}".replace('-', '–')

        /**
         * A white-on-transparent icon of [text] in the pixel font, as large as fits [sizePx]. Status bar
         * icons are masks: only the alpha channel matters, so the colour is irrelevant and white is safe.
         */
        fun iconBitmap(text: String, sizePx: Int): Bitmap {
            val size = max(16, sizePx)
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val units = max(1, PixelFont.widthUnits(text))
            val scale = max(1, min((size - 2) / units, (size - 2) / PixelFont.ROWS))
            val x = (size - units * scale) / 2
            val y = (size - PixelFont.ROWS * scale) / 2
            PixelFont.draw(Canvas(bmp), text, x, y, Color.WHITE, scale)
            return bmp
        }

        /** Posts or removes the notification for the current setting. Off the main thread: it may fetch. */
        fun refresh(context: Context) {
            if (!enabled(context)) {
                cancel(context, ID_STATUS)
                return
            }
            val source = widgetSources(context).firstOrNull() ?: fromAppCity(context) ?: return
            val now = System.currentTimeMillis()
            val weather = source.weather.rebasedTo(now)
            val texts = CapacitorStorage.lang(context).texts
            ensureChannels(context, texts)

            val temperature = weather.currentTemperature
            val iconPx = Math.round(24 * context.resources.displayMetrics.density)
            val content = WidgetContent.build(weather, WidgetDensity.MINIMAL, offline = false, texts = texts, pollen = false)
            val degrees = if (temperature.isNaN()) "--°" else "${Math.round(temperature)}°"
            val public = NotificationCompat.Builder(context, CHANNEL_STATUS)
                .setSmallIcon(IconCompat.createWithBitmap(iconBitmap(iconText(temperature), iconPx)))
                .setContentTitle(degrees)
                .build()
            val builder = NotificationCompat.Builder(context, CHANNEL_STATUS)
                .setSmallIcon(IconCompat.createWithBitmap(iconBitmap(iconText(temperature), iconPx)))
                .setContentTitle("$degrees · ${source.city.name}")
                .setContentText(content.heroLine)
                .setContentIntent(openApp(context, source.city))
                .setDeleteIntent(dismissIntent(context))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setShowWhen(false)
                .setLocalOnly(true)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                // The place name stays off the lock screen: there, only the number.
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(public)
            post(context, ID_STATUS, builder)
        }

        /** With no widget at all, the place the app last had open, fetched (it is cached by [WeatherRepository]'s caller). */
        private fun fromAppCity(context: Context): Source? {
            val city = CapacitorStorage.lastAppCity(context) ?: return null
            return try {
                Source(city, WeatherRepository.fetch(context, city, null), System.currentTimeMillis())
            } catch (e: Exception) {
                Log.w(TAG, "could not fetch the forecast for the status bar temperature", e)
                null
            }
        }

        private fun dismissIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context,
            7_200,
            Intent(context, StatusBarDismissReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    // ---------------------------------------------------------------- the countdown to the rain

    object LiveRain {

        /** From this far out the countdown appears. */
        const val WINDOW_MIN = 60

        /** A forecast older than this no longer says when rain starts. */
        const val MAX_AGE_MIN = 45

        /** While a countdown is up, look at the forecast again this often. */
        const val RECHECK_MINUTES = 10L

        /** Right after an alert has rung in the card it is left alone this long: an update would cut the sound short. */
        const val RING_MS = 60_000L

        /** What the card says: raining or about to, until when, where. [targetMillis] is when the clock counts to. */
        data class Plan(
            val city: WidgetCity,
            val ongoing: Boolean,
            /** Minutes to the start (not raining) or to the end (raining, when known). */
            val minutes: Int?,
            val targetMillis: Long?,
            val totalMm: Double,
            val kind: RainWindow.Kind = RainWindow.Kind.RAIN,
            /** The whole of this rain, in epoch ms: which rain the card is about, for [AlertLog]. */
            val from: Long = 0L,
            val to: Long = 0L,
        ) {
            /** Whether [said] was about this rain. */
            internal fun isFrom(said: Said): Boolean =
                said.news.topic in setOf(Topic.RAIN, Topic.RAIN_END) && AlertLog.samePlace(said.place, city) &&
                    said.news.meets(News(Topic.RAIN, Rank.CARD, from, to))
        }

        /**
         * The most pressing rain among [sources] at [nowMillis], or null if there is none worth a card:
         * a place where it is raining now comes first, then the nearest start within [WINDOW_MIN].
         * Forecasts older than [MAX_AGE_MIN] are ignored, and so is rain whose card was swiped away. Rain
         * that has rung in the card ([said]) keeps it until it is over, so that two rainy places do not
         * take turns in it. Pure, so it is tested without a device.
         */
        fun choose(sources: List<Source>, nowMillis: Long, said: List<Said> = emptyList()): Plan? {
            val plans = sources.mapNotNull { s ->
                if (nowMillis - s.fetchedAtMillis > MAX_AGE_MIN * 60_000L) return@mapNotNull null
                val r = RainNowcast.forWeather(s.weather, nowMillis) ?: return@mapNotNull null
                val rain = AlertTimes.rain(s.weather, nowMillis) ?: return@mapNotNull null
                val minutes = when {
                    r.ongoing -> r.endsInMinutes
                    r.startsInMinutes != null && r.startsInMinutes <= WINDOW_MIN -> r.startsInMinutes
                    else -> return@mapNotNull null
                }
                Plan(s.city, r.ongoing, minutes, minutes?.let { nowMillis + it * 60_000L }, r.totalMm, rain.kind, rain.from, rain.to)
            }
            return plans.filterNot { plan -> said.any { it.dismissed && plan.isFrom(it) } }
                .sortedWith(
                    compareBy<Plan> { plan -> said.none { it.id == ID_LIVE_RAIN && plan.isFrom(it) } }
                        .thenBy { !it.ongoing }.thenBy { it.minutes ?: Int.MAX_VALUE },
                ).firstOrNull()
        }

        fun title(plan: Plan, texts: Texts): String {
            val minutes = plan.minutes?.let { RainNowcast.roundForSpeech(it) }
            return when {
                plan.kind != RainWindow.Kind.RAIN && plan.ongoing -> texts.nowcastOngoing(plan.kind, minutes).replaceFirstChar(Char::uppercaseChar)
                plan.kind != RainWindow.Kind.RAIN -> texts.nowcastStart(plan.kind, minutes ?: 0).replaceFirstChar(Char::uppercaseChar)
                plan.ongoing -> texts.liveRainOngoingTitle(minutes?.takeIf { it > 0 })
                else -> texts.liveRainStartTitle(minutes ?: 0)
            }
        }

        /** "Wrocław · ok. 1,2 mm" (the amount only when it is worth saying). */
        fun body(plan: Plan, texts: Texts): String {
            if (plan.totalMm < MIN_MM_TO_SAY) return plan.city.name
            val number = String.format(Locale.US, "%.1f", plan.totalMm).let { if (texts.lang == Lang.PL) it.replace('.', ',') else it }
            return "${plan.city.name} · ${texts.liveRainAmount(number)}"
        }

        private const val MIN_MM_TO_SAY = 0.3

        /** The card is wanted, in the app's settings and in the system's. */
        private fun available(context: Context): Boolean =
            CapacitorStorage.liveRainEnabled(context) && WeatherNotifier.system.open(context, CHANNEL_LIVE_RAIN)

        /** Whether the card is up right now (the worker then looks again soon). */
        fun active(context: Context): Boolean =
            available(context) && choose(widgetSources(context), WeatherNotifier.system.now(), AlertLog.load(context)) != null

        /**
         * The card for the rain at [city] by the forecast just fetched, for an alert about it to ring in. Null when the
         * card is off, swiped away or taken by another place's rain.
         */
        internal fun planFor(context: Context, city: WidgetCity, weather: WeatherApi.WeatherData): Plan? {
            if (!available(context)) return null
            val now = WeatherNotifier.system.now()
            val others = widgetSources(context).filterNot { AlertLog.samePlace(it.city, city) }
            return choose(others + Source(city, weather, now), now, AlertLog.load(context))?.takeIf { it.city == city }
        }

        /** Posts, updates or removes the card, without a sound. */
        fun refresh(context: Context) {
            synchronized(AlertLog) { refreshLocked(context) }
        }

        private fun refreshLocked(context: Context) {
            val system = WeatherNotifier.system
            val now = system.now()
            val log = AlertLog.load(context)
            val plan = if (available(context)) choose(widgetSources(context), now, log) else null
            // Alerts about this rain: the one that rang in the card, or one that went out before there was a card.
            val told = log.filter { it.id != 0 && plan?.isFrom(it) == true }
            // What has only just rung in the card stays, even if this is another widget's refresh and its forecast is older.
            if (log.any { (it.id == ID_LIVE_RAIN || it in told) && now - it.at in 0 until RING_MS }) return
            if (plan == null) {
                system.cancel(context, ID_LIVE_RAIN)
            } else {
                // From here on the card says what they said.
                told.map { it.id }.distinct().filter { it != ID_LIVE_RAIN }.forEach { system.cancel(context, it) }
                val texts = CapacitorStorage.lang(context).texts
                val note = told.lastOrNull { it.note != null && it.news.to > now }?.note
                val text = listOfNotNull(body(plan, texts), note).joinToString(" · ")
                val expanded = told.lastOrNull()?.tail?.let { "$text\n\n$it" }
                system.post(context, Alert(ID_LIVE_RAIN, CHANNEL_LIVE_RAIN, title(plan, texts), text, plan.city, expanded, card = plan, quiet = true))
            }
            val inCard = log.map { if (it in told) it.copy(id = ID_LIVE_RAIN) else if (it.id == ID_LIVE_RAIN) it.copy(id = 0) else it }
            if (inCard != log) AlertLog.save(context, inCard)
        }

        /** The card about the rain [from]..[to] at [city] was swiped away: it stays away for as long as that rain lasts. */
        fun dismissed(context: Context, city: WidgetCity, from: Long, to: Long) {
            synchronized(AlertLog) {
                val log = AlertLog.load(context).map { if (it.id == ID_LIVE_RAIN) it.copy(id = 0) else it }
                AlertLog.save(context, log + Said(News(Topic.RAIN, Rank.CARD, from, to), city, WeatherNotifier.system.now(), id = 0, dismissed = true))
            }
        }

        /** Draws the card. An alert that rings in it comes on the rain alerts' own channel; every update after that is silent. */
        internal fun show(context: Context, alert: Alert, plan: Plan) {
            val texts = CapacitorStorage.lang(context).texts
            ensureChannels(context, texts)
            // If nothing refreshes it again, it goes by itself some time after it stops being true.
            val timeout = ((plan.minutes ?: 45) + 30) * 60_000L
            val builder = NotificationCompat.Builder(context, alert.channelId)
                .setSmallIcon(if (plan.kind == RainWindow.Kind.SNOW) R.drawable.ic_stat_snow else R.drawable.ic_stat_rain)
                .setContentTitle(alert.title)
                .setContentText(alert.text)
                .setContentIntent(openApp(context, plan.city))
                .setDeleteIntent(dismissIntent(context, plan, System.currentTimeMillis() + timeout))
                .setOngoing(true)
                .setOnlyAlertOnce(alert.quiet)
                .setSilent(alert.quiet)
                // An alert reaches a watch too; the countdown that follows does not.
                .setLocalOnly(alert.quiet)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setTimeoutAfter(timeout)
            if (alert.expanded != null) builder.setStyle(NotificationCompat.BigTextStyle().bigText(alert.expanded))
            if (plan.targetMillis != null) {
                // The countdown ticks in the system UI, with no help from us.
                builder.setShowWhen(true)
                    .setWhen(plan.targetMillis)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)
            } else {
                // Nothing to count down to: without a text of its own the chip would be an icon only.
                builder.setShowWhen(false).setShortCriticalText(texts.liveRainChip)
            }
            // Android 16+: ask to be a "live update", which gets a chip in the status bar.
            builder.addExtras(Bundle().apply { putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true) })
            post(context, ID_LIVE_RAIN, builder)
        }

        /** [android.app.Notification.EXTRA_REQUEST_PROMOTED_ONGOING] (API 36); older systems ignore the extra. */
        private const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"

        internal const val ACTION_DISMISSED = "dev.pi0trdotsys.homebrewweather.LIVE_RAIN_DISMISSED"
        private const val EXTRA_PLACE = "place"
        private const val EXTRA_FROM = "from"
        private const val EXTRA_TO = "to"
        private const val EXTRA_EXPIRES = "expires"

        private fun dismissIntent(context: Context, plan: Plan, expiresAt: Long): PendingIntent = PendingIntent.getBroadcast(
            context,
            7_300,
            Intent(context, StatusBarDismissReceiver::class.java).setAction(ACTION_DISMISSED)
                .putExtra(EXTRA_PLACE, plan.city.toJson()).putExtra(EXTRA_FROM, plan.from).putExtra(EXTRA_TO, plan.to)
                .putExtra(EXTRA_EXPIRES, expiresAt),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        internal fun onDismissed(context: Context, intent: Intent) {
            // The system reports a card that has run out ([show]'s timeout) the same way as one swiped away.
            if (System.currentTimeMillis() >= intent.getLongExtra(EXTRA_EXPIRES, 0L)) return
            val city = WidgetCity.fromJson(intent.getStringExtra(EXTRA_PLACE)) ?: return
            dismissed(context, city, intent.getLongExtra(EXTRA_FROM, 0L), intent.getLongExtra(EXTRA_TO, 0L))
        }
    }
}

/**
 * The user swiped one of the two away, and it would otherwise come back with the next refresh. For the status bar
 * temperature, which is always there, that means "switch it off" (the setting is shared with the app's settings screen);
 * for the countdown to the rain, "not for this rain".
 */
class StatusBarDismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == LiveNotifications.LiveRain.ACTION_DISMISSED) LiveNotifications.LiveRain.onDismissed(context, intent)
        else CapacitorStorage.setStatusBarTempEnabled(context, false)
    }
}
