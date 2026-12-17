package dev.pi0trdotsys.homebrewweather.widget

/**
 * Rain coming, from the radar itself: how the rain moved between two frames, carried forward to see whether it reaches the
 * place. A crude extrapolation (one shift for the whole picture, rain neither growing nor fading), which is exactly why it is
 * only worth a sentence when it says the rain is near: it is a second opinion next to the forecast, not a replacement.
 *
 * Works on the 32 x 32 cells of [RadarBackdrop]: each is about 6 km, the place is the middle of the grid, and the two frames are
 * [FRAME_GAP_MIN] minutes apart.
 */
object RadarNowcast {

    /** Minutes between the two frames the shift is measured over. */
    const val FRAME_GAP_MIN = 20

    /** The most the rain may move between the frames, in cells, in each direction. */
    const val MAX_SHIFT = 4

    /** Rain in fewer cells than this in the older frame is too little to tell how it moves. */
    const val MIN_CELLS = 6

    /** How far ahead to look, in multiples of the frame gap. */
    const val STEPS = 3

    /** "Near the place": the cells within this many of the middle. */
    const val NEAR = 1

    private const val G = RadarBackdrop.GRID
    private val MID = G / 2

    /**
     * The shift (dx, dy), in cells over [FRAME_GAP_MIN] minutes, that best carries the rain of [older] onto [newer]; null when
     * there is too little rain to tell, or the best answer is "it did not move" (nothing to extrapolate).
     */
    fun shift(older: IntArray, newer: IntArray, minCells: Int = MIN_CELLS): Pair<Int, Int>? {
        if (older.count { it > 0 } < minCells) return null
        var best: Pair<Int, Int>? = null
        var bestScore = -1
        for (dy in -MAX_SHIFT..MAX_SHIFT) for (dx in -MAX_SHIFT..MAX_SHIFT) {
            var score = 0
            for (y in 0 until G) for (x in 0 until G) {
                if (older[y * G + x] == 0) continue
                val nx = x + dx
                val ny = y + dy
                if (nx in 0 until G && ny in 0 until G && newer[ny * G + nx] > 0) score++
            }
            // on a tie the smaller move wins: when in doubt, call it still
            if (score > bestScore || (score == bestScore && best != null && Math.abs(dx) + Math.abs(dy) < Math.abs(best.first) + Math.abs(best.second))) {
                bestScore = score
                best = dx to dy
            }
        }
        if (best == null || bestScore < minCells / 2 || best == 0 to 0) return null
        return best
    }

    /** Only the heavy cells of [cells] (level 2 in [RadarBackdrop]), as a 0/1 picture: the cores that may be a storm. */
    fun heavyOnly(cells: IntArray): IntArray = IntArray(cells.size) { if (cells[it] >= 2) 1 else 0 }

    /** Heavy cores are small, so fewer cells are enough to tell how they move. */
    const val MIN_HEAVY_CELLS = 3

    /** Whether it is raining on the place's own cells in [cells] now. */
    fun rainingAtPlace(cells: IntArray): Boolean = cells[MID * G + MID] > 0

    /**
     * Minutes until the rain in [newer], moving by [shift] per [FRAME_GAP_MIN], reaches the place; null if it will not within
     * [STEPS] gaps, or if it is already there.
     */
    fun minutesUntilRain(newer: IntArray, shift: Pair<Int, Int>): Int? {
        if (rainingAtPlace(newer)) return null
        for (k in 1..STEPS) {
            // check the middle of the interval too, so a fast front is not skipped between two whole steps
            for (sub in 1..4) {
                val steps = k - 1 + sub / 4f
                val frac = (steps * FRAME_GAP_MIN).toInt()
                if (nearAt(newer, shift, steps)) return frac
            }
        }
        return null
    }

    private fun nearAt(cells: IntArray, shift: Pair<Int, Int>, steps: Float): Boolean {
        for (y in 0 until G) for (x in 0 until G) {
            if (cells[y * G + x] == 0) continue
            val nx = x + Math.round(shift.first * steps)
            val ny = y + Math.round(shift.second * steps)
            if (Math.abs(nx - MID) <= NEAR && Math.abs(ny - MID) <= NEAR) return true
        }
        return false
    }
}
