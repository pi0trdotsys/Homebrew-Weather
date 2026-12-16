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

    private const val GLOW_ALPHA = 56

    /** Whole pixels per font cell for a [sp]-sized figure on a screen of [density]; at least 2, so it stays a pixel font. */
    fun scaleFor(sp: Float, density: Float): Int = max(2, (sp * density * CAP / PixelFont.ROWS).toInt())

    /** How much bigger than the text it replaces the figures are drawn, when the width allows: the temperature is the widget's point. */
    const val BOOST = 1.3f

    /**
     * The scale to draw "[text]" at: [BOOST] times [scaleFor] but never wider than [maxWidthPx], and never below what the
     * unboosted size would be (a narrow widget keeps the size the solver gave it).
     */
    fun boostedScale(text: String, sp: Float, density: Float, maxWidthPx: Int): Int {
        val base = scaleFor(sp, density)
        var s = max(base, (base * BOOST).toInt())
        while (s > base && widthFor(text, s) > maxWidthPx) s--
        return s
    }

    /** Width in pixels of [text] plus the unit at [scale]. */
    fun widthFor(text: String, scale: Int): Int =
        (PixelFont.widthUnits(text) + PixelFont.GAP) * scale + PixelFont.widthUnits("C") * unitScale(scale)

    fun unitScale(scale: Int): Int = max(1, scale / UNIT_DIVISOR)

    fun render(context: Context, text: String, sp: Float, maxWidthDp: Float, color: Int, unitColor: Int): Bitmap {
        val density = context.resources.displayMetrics.density
        val scale = boostedScale(text, sp, density, (maxWidthDp * density).toInt())
        val h = PixelFont.ROWS * scale
        val pad = max(1, scale / 2)
        val bmp = Bitmap.createBitmap(max(1, widthFor(text, scale)) + 2 * pad, h + 2 * pad, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        // a soft glow: the same figures a half cell bigger in each direction, faint, under the crisp ones
        val halo = (color and 0x00FFFFFF) or (GLOW_ALPHA shl 24)
        val g = max(1, scale / 2)
        for ((dx, dy) in listOf(-g to 0, g to 0, 0 to -g, 0 to g)) PixelFont.draw(canvas, text, pad + dx, pad + dy, halo, scale)
        val end = PixelFont.draw(canvas, text, pad, pad, color, scale)
        // the unit sits on the figures' baseline
        val us = unitScale(scale)
        PixelFont.draw(canvas, "C", end, pad + h - PixelFont.ROWS * us, unitColor, us)
        return bmp
    }
}
