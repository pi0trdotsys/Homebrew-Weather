package dev.pi0trdotsys.homebrewweather.widget

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Travel mode: when the place on show is far from another place on the widget (home, with a phone that follows its location
 * away from it), the meta line says what it is like back there, "dom 8°", without adding it by hand or switching to it. It is
 * only the temperature, read from the forecast that place already has cached from its last refresh.
 */
object TravelNote {

    /** Places closer than this are the same neighbourhood, not a trip. */
    const val FAR_KM = 100.0

    /** A cached forecast older than this is too old to call "what it is like there". */
    const val MAX_AGE_MS = 12 * 3_600_000L

    fun distanceKm(a: WidgetCity, b: WidgetCity): Double {
        val r = 6371.0
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * r * asin(sqrt(h))
    }

    /** The place to report on: the first fixed place in the list at least [FAR_KM] from the one on show; null if none. */
    fun homeFor(state: Places.State): WidgetCity? {
        val here = state.current ?: return null
        return state.list.firstOrNull { c -> !c.isLive && !Places.same(c, here) && distanceKm(c, here) >= FAR_KM }
    }

    /** "dom 8°" as a readout, or null when the temperature is unknown. */
    fun readout(home: WidgetCity, tempC: Double, texts: Texts): Readout? {
        if (tempC.isNaN()) return null
        val t = tempC.roundToInt()
        return Readout(null, texts.homeShort(t), texts.homeAt(home.name, t), MetaTint.CYAN)
    }
}
