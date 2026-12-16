package dev.pi0trdotsys.homebrewweather.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import kotlin.math.max

/**
 * The tall layout's big temperature, drawn in the pixel font with its unit ("20°" and a small "C" on its baseline), as one
 * picture. It used to be a monospace TextView, which is why the widget looked like two apps: pixel figures in the compact and
 * wide layouts, a system font here.
 *
 * The size follows the layout solver's [WidgetMetrics.heroTempSp]: a pixel cell is a whole number of pixels, chosen so the
 * figures stand as tall as the text they replace and are never wider (see [scaleFor]).
 */
object HeroTemp {

    /** Cap height of the monospace type this replaces, as a fraction of its size. */
    private const val CAP = 0.72f

    /** The unit is this many times smaller than the figures (in whole pixels per cell, at least 1). */
    private const val UNIT_DIVISOR = 3

    /** Whole pixels per font cell for a [sp]-sized figure on a screen of [density]; at least 2, so it stays a pixel font. */
    fun scaleFor(sp: Float, density: Float): Int = max(2, (sp * density * CAP / PixelFont.ROWS).toInt())

    /** Width in pixels of [text] plus the unit at [scale]. */
    fun widthFor(text: String, scale: Int): Int =
        (PixelFont.widthUnits(text) + PixelFont.GAP) * scale + PixelFont.widthUnits("C") * unitScale(scale)

    fun unitScale(scale: Int): Int = max(1, scale / UNIT_DIVISOR)

    fun render(context: Context, text: String, sp: Float, color: Int, unitColor: Int): Bitmap {
        val scale = scaleFor(sp, context.resources.displayMetrics.density)
        val h = PixelFont.ROWS * scale
        val bmp = Bitmap.createBitmap(max(1, widthFor(text, scale)), h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val end = PixelFont.draw(canvas, text, 0, 0, color, scale)
        // the unit sits on the figures' baseline
        val us = unitScale(scale)
        PixelFont.draw(canvas, "C", end, h - PixelFont.ROWS * us, unitColor, us)
        return bmp
    }
}
