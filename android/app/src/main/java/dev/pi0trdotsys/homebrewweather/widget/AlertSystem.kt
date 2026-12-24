package dev.pi0trdotsys.homebrewweather.widget

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/** One notification as the alert rules see it; [WeatherNotifier.show] and [LiveNotifications.LiveRain.show] draw it. */
internal data class Alert(
    val id: Int,
    val channelId: String,
    val title: String,
    val text: String,
    /** The place it is about, which a tap opens. */
    val city: WidgetCity,
    val expanded: String? = null,
    val priority: Int = NotificationCompat.PRIORITY_DEFAULT,
    /** Drawn large in the expanded picture: "-3°". */
    val figure: String? = null,
    /** Set when this is the countdown card. */
    val card: LiveNotifications.LiveRain.Plan? = null,
    /** An update of what is already there: it makes no sound. */
    val quiet: Boolean = false,
)

/** What the alert rules need of a phone, so that a test can live through a day of weather without one (OneAlertPerEventTest). */
internal interface AlertSystem {
    fun now(): Long

    /** Whether the app may post notifications at all. */
    fun allowed(context: Context): Boolean

    /** Whether the channel is on in the system's settings: what is posted to one that is off, nobody sees. */
    fun open(context: Context, channelId: String): Boolean

    fun post(context: Context, alert: Alert)

    fun cancel(context: Context, id: Int)

    /** Asks for another look at the weather in [minutes]. */
    fun lookAgain(context: Context, minutes: Long)
}

internal object AndroidAlertSystem : AlertSystem {
    override fun now(): Long = System.currentTimeMillis()

    override fun allowed(context: Context): Boolean = WeatherNotifier.hasPermission(context)

    override fun open(context: Context, channelId: String): Boolean =
        NotificationManagerCompat.from(context).getNotificationChannelCompat(channelId)?.importance != NotificationManagerCompat.IMPORTANCE_NONE

    override fun post(context: Context, alert: Alert) =
        if (alert.card != null) LiveNotifications.LiveRain.show(context, alert, alert.card) else WeatherNotifier.show(context, alert)

    override fun cancel(context: Context, id: Int) = NotificationManagerCompat.from(context).cancel(id)

    override fun lookAgain(context: Context, minutes: Long) = WeatherWorker.scheduleRecheck(context, minutes)
}
