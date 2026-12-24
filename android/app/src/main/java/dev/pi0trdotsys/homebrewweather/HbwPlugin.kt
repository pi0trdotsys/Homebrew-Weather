package dev.pi0trdotsys.homebrewweather

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.getcapacitor.JSArray
import com.getcapacitor.JSObject
import com.getcapacitor.PermissionState
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin
import com.getcapacitor.annotation.Permission
import com.getcapacitor.annotation.PermissionCallback
import dev.pi0trdotsys.homebrewweather.update.ReleaseFeed
import dev.pi0trdotsys.homebrewweather.update.UpdateChecker
import dev.pi0trdotsys.homebrewweather.update.UpdateEvents
import dev.pi0trdotsys.homebrewweather.update.UpdateInstaller
import dev.pi0trdotsys.homebrewweather.update.UpdateRequest
import dev.pi0trdotsys.homebrewweather.update.UpdateWorker
import dev.pi0trdotsys.homebrewweather.widget.CapacitorStorage
import dev.pi0trdotsys.homebrewweather.widget.DeviceGeocoder
import dev.pi0trdotsys.homebrewweather.widget.DiagLog
import dev.pi0trdotsys.homebrewweather.widget.LiveNotifications
import dev.pi0trdotsys.homebrewweather.widget.StripWidgetProvider
import dev.pi0trdotsys.homebrewweather.widget.TempWidgetProvider
import dev.pi0trdotsys.homebrewweather.widget.WeatherApi
import dev.pi0trdotsys.homebrewweather.widget.WeatherNotifier
import dev.pi0trdotsys.homebrewweather.widget.WeatherWorker
import dev.pi0trdotsys.homebrewweather.widget.WeatherWidgetProvider
import dev.pi0trdotsys.homebrewweather.widget.WidgetCity
import dev.pi0trdotsys.homebrewweather.widget.WidgetPrefs
import java.util.concurrent.Executors

/**
 * The few things the web app needs from the native side, exposed as the
 * Capacitor plugin "Hbw" (see src/lib/native.ts).
 *
 * - [reverseGeocode]: a place name for GPS coordinates from the device's own
 *   geocoder. The web app used Open-Meteo's `/v1/reverse`, which answers 404
 *   for every coordinate, so a located position always showed as
 *   "unknown_location". The widget switched to the device geocoder long ago
 *   (DeviceGeocoder); now the app does too.
 * - [notificationStatus] / [requestNotifications]: notification permission,
 *   asked for when the user turns a notification on or sends a test — the
 *   moment it's obviously needed — rather than only when adding a widget.
 * - [sendTestNotifications]: one of each notification, right now, from real
 *   data (WeatherNotifier.sendTest).
 * - [widgetStatus] / [requestPinWidget]: whether the launcher can pin a widget
 *   from inside the app (Android 8+, launcher permitting), how many are placed,
 *   and asking it to. Adding a widget otherwise means knowing to long-press the
 *   home screen.
 * - [refreshWidgets]: re-render every widget, so a language or tone change in
 *   the app shows on the home screen immediately rather than at the next
 *   scheduled refresh.
 */
@CapacitorPlugin(
    name = "Hbw",
    permissions = [
        Permission(strings = [Manifest.permission.POST_NOTIFICATIONS], alias = HbwPlugin.NOTIFICATIONS),
    ],
)
class HbwPlugin : Plugin() {

    private val executor = Executors.newSingleThreadExecutor()

    @PluginMethod
    fun reverseGeocode(call: PluginCall) {
        val lat = call.getDouble("lat")
        val lon = call.getDouble("lon")
        if (lat == null || lon == null) {
            call.reject("lat and lon are required")
            return
        }
        executor.execute {
            val name = DeviceGeocoder.cityName(context, lat, lon)
            call.resolve(JSObject().apply { put("name", name) })
        }
    }

    /** Opens the calendar app's "new event" screen, filled in; no permission is needed because the user saves it themselves. */
    @PluginMethod
    fun addCalendarEvent(call: PluginCall) {
        val title = call.getString("title")
        val start = call.getDouble("start")
        val end = call.getDouble("end")
        if (title.isNullOrEmpty() || start == null || end == null) {
            call.reject("title, start and end are required")
            return
        }
        try {
            val intent = Intent(Intent.ACTION_INSERT).apply {
                data = android.provider.CalendarContract.Events.CONTENT_URI
                putExtra(android.provider.CalendarContract.Events.TITLE, title)
                putExtra(android.provider.CalendarContract.Events.DESCRIPTION, call.getString("notes") ?: "")
                putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, start.toLong())
                putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, end.toLong())
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            call.resolve(JSObject().apply { put("opened", true) })
        } catch (e: Exception) {
            call.resolve(JSObject().apply { put("opened", false) })
        }
    }

    /** Hands a PNG (base64, no prefix) to Android's share sheet, through the app's own FileProvider. */
    @PluginMethod
    fun shareImage(call: PluginCall) {
        val b64 = call.getString("png")
        if (b64.isNullOrEmpty()) {
            call.reject("png is required")
            return
        }
        executor.execute {
            try {
                val dir = java.io.File(context.cacheDir, "share").apply { mkdirs() }
                val file = java.io.File(dir, "homebrew-weather.png")
                file.writeBytes(android.util.Base64.decode(b64, android.util.Base64.DEFAULT))
                val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(send, null).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(chooser)
                call.resolve(JSObject().apply { put("shared", true) })
            } catch (e: Exception) {
                call.resolve(JSObject().apply { put("shared", false) })
            }
        }
    }

    @PluginMethod
    fun notificationStatus(call: PluginCall) {
        call.resolve(statusObject())
    }

    @PluginMethod
    fun requestNotifications(call: PluginCall) {
        if (Build.VERSION.SDK_INT < 33 || getPermissionState(NOTIFICATIONS) == PermissionState.GRANTED) {
            call.resolve(statusObject())
            return
        }
        requestPermissionForAlias(NOTIFICATIONS, call, "notificationPermissionResult")
    }

    @PermissionCallback
    private fun notificationPermissionResult(call: PluginCall) {
        call.resolve(statusObject())
    }

    @PluginMethod
    fun sendTestNotifications(call: PluginCall) {
        if (!WeatherNotifier.hasPermission(context)) {
            call.resolve(statusObject().apply { put("sent", 0) })
            return
        }
        executor.execute {
            try {
                val city = testCity()
                if (city == null) {
                    call.reject("no city yet")
                    return@execute
                }
                val weather = WeatherApi.fetchWeather(city.lat, city.lon)
                val sent = WeatherNotifier.sendTest(context, city, weather)
                call.resolve(statusObject().apply { put("sent", sent) })
            } catch (e: Exception) {
                call.reject("could not fetch the forecast: ${e.message}")
            }
        }
    }

    @PluginMethod
    fun refreshWidgets(call: PluginCall) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = WeatherWidgetProvider.allWidgetIds(context)
        ids.forEach { WeatherWidgetProvider.refreshWidget(context, manager, it) }
        call.resolve(JSObject().apply { put("count", ids.size) })
    }

    @PluginMethod
    fun widgetStatus(call: PluginCall) {
        call.resolve(
            JSObject().apply {
                put("pinSupported", canPinWidget())
                put("count", WeatherWidgetProvider.allWidgetIds(context).size)
            },
        )
    }

    /**
     * The facts the "widget health" screen judges: how many widgets are placed, when the freshest forecast was written, whether
     * notifications are allowed, whether Android leaves the app unrestricted in the background, and who made the phone (some
     * makers kill background work on their own, with a switch of their own).
     */
    @PluginMethod
    fun widgetHealth(call: PluginCall) {
        val ids = WeatherWidgetProvider.allWidgetIds(context)
        val last = ids.maxOfOrNull { WidgetPrefs.getCachedWeatherUpdatedAt(context, it) } ?: 0L
        val power = context.getSystemService(android.content.Context.POWER_SERVICE) as PowerManager
        call.resolve(
            JSObject().apply {
                put("count", ids.size)
                put("lastUpdateAt", last)
                put("notificationsGranted", WeatherNotifier.hasPermission(context))
                put("batteryUnrestricted", power.isIgnoringBatteryOptimizations(context.packageName))
                put("manufacturer", Build.MANUFACTURER.lowercase())
                // Android 11+ "pause app activity if unused" (the app's hibernation): on by default, and it stops background refreshes
                put("pausedWhenUnused", Build.VERSION.SDK_INT >= 30 && !context.packageManager.isAutoRevokeWhitelisted())
            },
        )
    }

    /** The on-device log of failures (see [DiagLog]), newest last; nothing leaves the phone unless the user shares it. */
    @PluginMethod
    fun diagLog(call: PluginCall) {
        call.resolve(JSObject().apply { put("text", DiagLog.read(context)) })
    }

    @PluginMethod
    fun clearDiagLog(call: PluginCall) {
        DiagLog.clear(context)
        call.resolve()
    }

    /** Opens a system settings screen: the battery optimisation list, or this app's own page (where makers hide autostart). */
    @PluginMethod
    fun openSystemSettings(call: PluginCall) {
        val intent = when (call.getString("target")) {
            "battery" -> Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            else -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val opened = try { context.startActivity(intent); true } catch (_: Exception) { false }
        call.resolve(JSObject().apply { put("opened", opened) })
    }

    /** The launcher shows its own confirmation and then opens the widget's setup screen. */
    @PluginMethod
    fun requestPinWidget(call: PluginCall) {
        if (!canPinWidget()) {
            call.resolve(JSObject().apply { put("requested", false) })
            return
        }
        // Which widget: the main one, or the 1x1 temperature or 4x1 strip.
        val component = when (call.getString("kind")) {
            "temp" -> ComponentName(context, TempWidgetProvider::class.java)
            "strip" -> ComponentName(context, StripWidgetProvider::class.java)
            else -> WeatherWidgetProvider.componentName(context)
        }
        val requested = try {
            AppWidgetManager.getInstance(context).requestPinAppWidget(component, null, null)
        } catch (e: Exception) {
            false
        }
        call.resolve(JSObject().apply { put("requested", requested) })
    }

    /**
     * The status bar temperature and the rain countdown follow their settings: called after either is
     * switched. Makes sure the periodic refresh runs (the temperature needs it even with no widget),
     * then brings the notifications up to date off the main thread.
     */
    @PluginMethod
    fun applyLiveNotifications(call: PluginCall) {
        if (CapacitorStorage.statusBarTempEnabled(context) || WeatherWidgetProvider.allWidgetIds(context).isNotEmpty()) {
            WeatherWorker.enqueuePeriodic(context)
        } else {
            WeatherWidgetProvider.cancelWorkIfNoWidgets(context)
        }
        Thread { LiveNotifications.refresh(context) }.start()
        call.resolve(statusObject())
    }

    private fun canPinWidget(): Boolean =
        Build.VERSION.SDK_INT >= 26 && AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported

    /** The app's own city, else the first widget's. */
    private fun testCity(): WidgetCity? =
        CapacitorStorage.lastAppCity(context)
            ?: WeatherWidgetProvider.allWidgetIds(context).asList().firstNotNullOfOrNull { WidgetPrefs.getCity(context, it) }

    private fun statusObject() = JSObject().apply {
        put("granted", WeatherNotifier.hasPermission(context))
    }

    // ---- updates (update/UpdateChecker.kt, update/UpdateInstaller.kt) ----

    private val updateExecutor = Executors.newSingleThreadExecutor()

    override fun load() {
        UpdateWorker.schedule(context)
        UpdateEvents.listener = { status, detail ->
            notifyListeners("updateStatus", JSObject().apply { put("status", status); put("detail", detail) })
        }
        UpdateEvents.progressListener = { done, total ->
            notifyListeners("updateProgress", JSObject().apply { put("done", done); put("total", total) })
        }
    }

    override fun handleOnStart() {
        super.handleOnStart()
        UpdateRequest.appOnScreen = true
    }

    override fun handleOnStop() {
        UpdateRequest.appOnScreen = false
        super.handleOnStop()
    }

    /** The notification was touched while the web app is already running; a fresh start asks by itself. */
    override fun handleOnResume() {
        super.handleOnResume()
        if (UpdateRequest.open) notifyListeners("updateRequested", JSObject())
    }

    /** What the user asked for by touching the "new version" notification; answered once. */
    @PluginMethod
    fun takeUpdateRequest(call: PluginCall) {
        call.resolve(JSObject().apply { put("open", UpdateRequest.open); put("install", UpdateRequest.install) })
        UpdateRequest.open = false
        UpdateRequest.install = false
    }

    /** The user has seen the new version in the app, so there is no need to notify about it. */
    @PluginMethod
    fun updateSeen(call: PluginCall) {
        UpdateChecker.markKnown(context)
        call.resolve()
    }

    private fun updateState(result: UpdateChecker.Result): JSObject = JSObject().apply {
        put("current", UpdateChecker.installedVersion(context)?.toString())
        put("canInstall", UpdateInstaller.canInstall(context))
        put("lastCheckedAt", UpdateChecker.lastCheckedAt(context))
        when (result) {
            is UpdateChecker.Result.Disabled -> put("state", "disabled")
            is UpdateChecker.Result.Current -> put("state", "current")
            is UpdateChecker.Result.Failed -> { put("state", "error"); put("message", result.message) }
            is UpdateChecker.Result.Available -> {
                put("state", "available")
                put("latest", result.release.version.toString())
                put("tag", result.release.tag)
                put("changes", JSArray(UpdateChecker.cachedChanges(context).map {
                    JSObject().apply { put("version", it.version.toString()); put("notes", ReleaseFeed.plainNotes(it.body, Int.MAX_VALUE)) }
                }))
                put("sizeBytes", result.release.apkSize)
                put("pageUrl", result.release.pageUrl)
            }
        }
    }

    /** Looks for a newer version: quietly (rate-limited, only if the setting is on) or, with `force`, right now. */
    @PluginMethod
    fun checkForUpdate(call: PluginCall) {
        val force = call.getBoolean("force", false) == true
        updateExecutor.execute {
            val result = try {
                UpdateChecker.check(context, force)
            } catch (e: Exception) {
                UpdateChecker.Result.Failed(e.message ?: "update check failed")
            }
            call.resolve(updateState(result))
        }
    }

    /**
     * Downloads and installs the version the last check found. Without Android's "install unknown apps" switch for
     * this app it opens that screen and answers `needs-permission`; otherwise it answers `started` at once and reports
     * through the `updateProgress` and `updateStatus` events.
     */
    @PluginMethod
    fun installUpdate(call: PluginCall) {
        val release = UpdateChecker.cachedAvailable(context)
        if (release == null) {
            call.resolve(JSObject().apply { put("state", "none") })
            return
        }
        if (!UpdateInstaller.canInstall(context)) {
            try {
                (activity ?: context).startActivity(UpdateInstaller.permissionIntent(context))
            } catch (e: Exception) {
                // the settings screen is not available on this device; the answer still says what is missing
            }
            call.resolve(JSObject().apply { put("state", "needs-permission") })
            return
        }
        UpdateChecker.markKnown(context)
        call.resolve(JSObject().apply { put("state", "started") })
        updateExecutor.execute { UpdateInstaller.update(context, release) }
    }

    companion object {
        const val NOTIFICATIONS = "notifications"
    }
}
