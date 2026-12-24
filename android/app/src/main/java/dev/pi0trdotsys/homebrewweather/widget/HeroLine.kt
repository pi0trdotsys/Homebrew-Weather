package dev.pi0trdotsys.homebrewweather.widget

import kotlin.math.max
import kotlin.math.min

/**
 * The hero's sentence as the main widget draws it: which of its wordings, how large (dp), and where.
 *
 * Its usual place is beside the weather icon, under the temperature, where it shares the width with the stat column. A rain
 * sentence is often too long for that: "pada, koniec za ok. 25 min" used to lose its end while the room under the icon was
 * empty. Such a sentence gets a row of its own, from the widget's left edge to its right one ([ownRow]). Only when that is
 * too short as well does it use fewer words. No wording depends on being cut to fit.
 */
data class HeroLine(val text: String, val textDp: Float, val ownRow: Boolean) {

    companion object {
        /** Width of one character of Android's `monospace` font, as a fraction of its size; measured 0.60 to 0.62. */
        const val MONO_ADVANCE = 0.62f

        /** Beside the icon the sentence may shrink to this fraction of its natural size before it takes its own row. */
        private const val BESIDE_MIN = 0.9f

        /** On its own row it may shrink to this fraction before it says less... */
        private const val OWN_ROW_MIN = 0.7f

        /** ...but not below this size (dp), the smallest type the widget uses for a sentence. */
        private const val READABLE_DP = 7.7f

        /** One of the two places: its width, and the smallest type (dp) allowed there. */
        private class Place(val ownRow: Boolean, val widthDp: Float, val smallestDp: Float)

        /**
         * Lays out the first of [wordings] (the fullest first, each complete on its own) that can be read whole.
         * [naturalDp] is the size the widget's scale asks for, [besideDp] and [rowDp] the width of the two places.
         * [ownRow] keeps the sentence in one of them; null leaves the choice to this function.
         */
        fun fit(wordings: List<String>, naturalDp: Float, besideDp: Float, rowDp: Float, ownRow: Boolean? = null): HeroLine {
            if (wordings.isEmpty()) return HeroLine("", naturalDp, ownRow ?: false)
            fun size(text: String, place: Place) = min(naturalDp, place.widthDp / (text.length * MONO_ADVANCE))
            val places = listOf(
                Place(ownRow = false, besideDp, naturalDp * BESIDE_MIN),
                Place(ownRow = true, rowDp, min(naturalDp, max(READABLE_DP, naturalDp * OWN_ROW_MIN))),
            ).filter { ownRow == null || it.ownRow == ownRow }
            for (text in wordings) for (place in places) {
                val textDp = size(text, place)
                if (textDp >= place.smallestDp) return HeroLine(text, textDp, place.ownRow)
            }
            // Smaller than anyone would like, but whole.
            return HeroLine(wordings.last(), size(wordings.last(), places.last()), places.last().ownRow)
        }
    }
}
