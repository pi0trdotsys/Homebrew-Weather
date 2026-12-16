package dev.pi0trdotsys.homebrewweather.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.max

/**
 * The retro screen over the widget: a dark line every [lineGap] pixels (scan lines), a darker rim (vignette) and a
 * transparent corner outside a rounded rectangle. Faint on purpose: the text under it has just been raised to AA contrast, and
 * this must not take that back, so [maxDarkening] bounds how much any pixel is darkened and a test holds it to that.
 */
object CrtOverlay {

    /** The most any pixel may be darkened (0..1): lines and rim together. */
    const val maxDarkening = 0.28f

    private const val LINE_ALPHA = 0.14f
    private const val RIM_ALPHA = 0.14f

    /** Pixels between scan lines, from the size of a dp. */
    fun lineGap(density: Float): Int = max(3, (density * 1.5f).toInt())

    /** The alpha (0..255) of the black the overlay puts on pixel row [y]: the line part only. */
    fun lineAlpha(y: Int, gap: Int): Int = if (y % gap == 0) (LINE_ALPHA * 255).toInt() else 0

    fun render(widthPx: Int, heightPx: Int, density: Float, cornerPx: Float): Bitmap {
        val w = max(16, widthPx)
        val h = max(16, heightPx)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint().apply { isAntiAlias = false }
        val gap = lineGap(density)
        paint.color = Color.argb((LINE_ALPHA * 255).toInt(), 0, 0, 0)
        var y = 0
        while (y < h) { canvas.drawRect(0f, y.toFloat(), w.toFloat(), y + 1f, paint); y += gap }
        // rim: clear in the middle, up to RIM_ALPHA black at the corners
        val r = Paint().apply {
            shader = RadialGradient(
                w / 2f, h / 2f, max(w, h) * 0.75f,
                intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb((RIM_ALPHA * 255).toInt(), 0, 0, 0)),
                floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), r)
        return bmp
    }
}
