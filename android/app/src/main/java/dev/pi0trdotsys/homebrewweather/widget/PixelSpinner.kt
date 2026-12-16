package dev.pi0trdotsys.homebrewweather.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint

/**
 * The "refreshing" mark: a ring of pixels with a bright head and a fading tail running round it, in the pixel language of the
 * rest of the widget instead of the system's smooth progress circle. [FRAMES] bitmaps are handed to a ViewFlipper that the
 * launcher turns itself (no timer of ours), the same way the live scene is.
 */
object PixelSpinner {

    const val FRAMES = 8

    /** The cells of a 5 × 5 ring, clockwise from the top left: 16 of them. */
    val RING: List<Pair<Int, Int>> = buildList {
        for (x in 0..4) add(x to 0)
        for (y in 1..4) add(4 to y)
        for (x in 3 downTo 0) add(x to 4)
        for (y in 3 downTo 1) add(0 to y)
    }

    /** Head and three tail steps, from brightest: alpha out of 255. */
    private val TAIL = intArrayOf(255, 170, 100, 55)

    /** The alpha (0 = unlit) of each ring cell in [frame]: the head moves two cells a frame, so eight frames make a lap. */
    fun alphas(frame: Int): IntArray {
        val head = Math.floorMod(frame, FRAMES) * (RING.size / FRAMES)
        val out = IntArray(RING.size)
        TAIL.forEachIndexed { step, a -> out[Math.floorMod(head - step, RING.size)] = a }
        return out
    }

    fun render(frame: Int, color: Int, cellPx: Int): Bitmap {
        val c = maxOf(1, cellPx)
        val bmp = Bitmap.createBitmap(5 * c, 5 * c, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint().apply { isAntiAlias = false }
        val a = alphas(frame)
        RING.forEachIndexed { i, (x, y) ->
            if (a[i] == 0) return@forEachIndexed
            paint.color = (a[i] shl 24) or (color and 0x00FFFFFF)
            canvas.drawRect((x * c).toFloat(), (y * c).toFloat(), ((x + 1) * c).toFloat(), ((y + 1) * c).toFloat(), paint)
        }
        return bmp
    }
}
