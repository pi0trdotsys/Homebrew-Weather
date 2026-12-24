package dev.pi0trdotsys.homebrewweather.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The layout of the two small widgets: the 1x1 that is only a temperature, and the 4x1 strip.
 *
 * Both are one picture the size of the footprint the host gave them, drawn in the pixel font
 * (the same way as the main widget's rain row and meta line), so there is no sp scaling to
 * fight, nothing clips, and the type is as large as the footprint allows in whole pixels. This
 * file is the pure part — where everything goes, and how text is fitted — so it is tested without
 * a device (CompactArtTest); [CompactWidgets] does the drawing and the RemoteViews.
 */
object CompactArt {

    /** A rectangle in pixels. */
    data class Box(val x: Int, val y: Int, val w: Int, val h: Int) {
        val right get() = x + w
        val bottom get() = y + h
    }

    // ---------------------------------------------------------------- the temperature

    /** "18°", "–3°"; "--°" while there is no temperature. (The font's long dash reads better as a minus.) */
    fun temperatureText(celsius: Double): String =
        if (celsius.isNaN()) "--°" else "${Math.round(celsius)}°".replace('-', '–')

    // ---------------------------------------------------------------- the 1x1

    /**
     * Where things go in the 1x1: the temperature as large as it fits, and — only if there is
     * one to show and room for it — a single readout (rain coming, a warning) in a band under it,
     * the pair centred vertically.
     */
    class TempLayout(val scale: Int, val temperature: Box, val readout: Box?)

    fun layoutTemp(w: Int, h: Int, text: String, hasReadout: Boolean): TempLayout {
        val pad = max(2, (min(w, h) * 0.07f).roundToInt())
        val availW = max(1, w - 2 * pad)
        val availH = max(1, h - 2 * pad)
        val bandH = if (hasReadout) (availH * 0.27f).toInt() else 0
        // A readout needs seven pixel rows at the very least.
        val withReadout = hasReadout && bandH >= PixelFont.ROWS
        val gap = if (withReadout) max(1, availH / 12) else 0
        val tempMaxH = availH - if (withReadout) bandH + gap else 0

        val units = max(1, PixelFont.widthUnits(text))
        val scale = max(1, min(availW / units, tempMaxH / PixelFont.ROWS))
        val tempW = units * scale
        val tempH = PixelFont.ROWS * scale

        val blockH = tempH + if (withReadout) gap + bandH else 0
        val top = pad + (availH - blockH) / 2
        val temperature = Box(pad + (availW - tempW) / 2, top, tempW, tempH)
        val readout = if (withReadout) Box(pad, top + tempH + gap, availW, bandH) else null
        return TempLayout(scale, temperature, readout)
    }

    // ---------------------------------------------------------------- the 4x1 strip

    /**
     * The strip, left to right: the weather icon, the temperature, a block of up to three rows of
     * text (the place, what the sky is doing, and a readout line), and — when the strip is wide
     * enough — the next 24 hours as a small curve.
     */
    class StripLayout(
        val icon: Box,
        val temperature: Box,
        val tempScale: Int,
        val text: Box,
        val rowScale: Int,
        val rows: Int,
        val curve: Box?,
    )

    fun layoutStrip(w: Int, h: Int, tempText: String, wantCurve: Boolean, wantMetaRow: Boolean): StripLayout {
        val pad = max(3, (h * 0.08f).roundToInt())
        val innerH = max(1, h - 2 * pad)

        val iconSize = max(8, (innerH * 0.62f).roundToInt())
        val icon = Box(pad, pad + (innerH - iconSize) / 2, iconSize, iconSize)

        val units = max(1, PixelFont.widthUnits(tempText))
        val tempScale = max(1, min((w * 0.27f).toInt() / units, (innerH * 0.58f).toInt() / PixelFont.ROWS))
        val tempW = units * tempScale
        val tempH = PixelFont.ROWS * tempScale
        val temperature = Box(icon.right + pad, pad + (innerH - tempH) / 2, tempW, tempH)

        val restLeft = temperature.right + pad * 2
        val rest = max(0, w - pad - restLeft)

        // The curve goes in only when what is left is wide relative to the strip's height.
        val curveW = if (wantCurve && rest >= (h * 2.6f).toInt()) (rest * 0.42f).toInt() else 0
        val textW = max(0, rest - if (curveW > 0) curveW + pad else 0)
        val curve = if (curveW > 0) Box(w - pad - curveW, pad, curveW, innerH) else null

        val rows = if (wantMetaRow && innerH >= 3 * PixelFont.ROWS * 2 + 4) 3 else 2
        // The tallest type that fits `rows` rows with a gap between them, but never huge.
        val rowScale = (innerH / (rows * PixelFont.ROWS + (rows - 1) * 2)).coerceIn(1, 4)
        val textH = rows * PixelFont.ROWS * rowScale + (rows - 1) * max(1, rowScale)
        val text = Box(restLeft, pad + (innerH - textH) / 2, textW, textH)
        return StripLayout(icon, temperature, tempScale, text, rowScale, rows, curve)
    }

    // ---------------------------------------------------------------- the wide layout

    /**
     * Whether a footprint of [widthDp] x [heightDp] is one the tall main layout wastes: wide and short, which
     * is what a 4x2 widget becomes when the home screen is turned to landscape. Pure.
     */
    fun isWide(widthDp: Int, heightDp: Int): Boolean =
        widthDp >= WIDE_MIN_WIDTH_DP && heightDp < WIDE_BELOW_HEIGHT_DP && widthDp >= (heightDp * WIDE_MIN_RATIO).toInt()

    const val WIDE_MIN_WIDTH_DP = 400
    const val WIDE_BELOW_HEIGHT_DP = 140
    const val WIDE_MIN_RATIO = 2.6f

    /**
     * The landscape layout: the strip's left half (icon, temperature, place, the sky, a readout line) and, in the width
     * the strip would leave empty, the next four days as columns of label, icon, temperatures and rain.
     * [days] are the four column boxes, left to right; the first is today's.
     */
    class WideLayout(
        val strip: StripLayout,
        val days: List<Box>,
        val daySeparatorTop: Int,
        val daySeparatorBottom: Int,
        /** The next 24 hours as a curve, between the text and the days; null when the width is too tight for it. */
        val curve: Box? = null,
        /** The footer line across the bottom, in [footerScale]; null when there is no room or nothing to say. */
        val footer: Box? = null,
        val footerScale: Int = 0,
    )

    /** The curve is worth its width only when the footprint is this much wider than tall. */
    const val WIDE_CURVE_MIN_RATIO = 4.2f

    /** The footer line needs a height of at least this, in dp, to sit under the columns without crushing them. */
    const val WIDE_FOOTER_MIN_HEIGHT_DP = 100

    /** The footer's type scale for a widget [h] px tall. */
    fun footerScaleFor(h: Int): Int = max(2, (h * 0.05f / PixelFont.ROWS).roundToInt())

    fun layoutWide(
        w: Int,
        h: Int,
        tempText: String,
        wantMetaRow: Boolean,
        wantCurve: Boolean = false,
        wantFooter: Boolean = false,
    ): WideLayout {
        val base = layoutStrip(w, h, tempText, wantCurve = false, wantMetaRow = wantMetaRow)
        val pad = max(3, (h * 0.08f).roundToInt())
        val footerScale = if (wantFooter) footerScaleFor(h) else 0
        val footerH = footerScale * PixelFont.ROWS
        val bodyReserve = if (wantFooter) footerH + pad else 0
        val innerH = max(1, h - 2 * pad - bodyReserve)
        // Smaller than the strip's: here the width is shared with four days, and the sky's sentence matters more than
        // a number the size of the widget.
        val iconSize = max(8, (innerH * 0.5f).roundToInt())
        val icon = Box(pad, pad + (innerH - iconSize) / 2, iconSize, iconSize)
        val units = max(1, PixelFont.widthUnits(tempText))
        val tempScale = max(1, min(base.tempScale, (innerH * 0.42f).toInt() / PixelFont.ROWS))
        val tempW = units * tempScale
        val tempH = PixelFont.ROWS * tempScale
        val temperature = Box(icon.right + pad, pad + (innerH - tempH) / 2, tempW, tempH)
        val restLeft = temperature.right + pad * 2
        val rest = max(0, w - pad - restLeft)
        val textW = (rest * 0.40f).toInt()
        val rightLeft = restLeft + textW + pad
        val rightW = max(0, w - pad - rightLeft)
        // The curve takes a third of what is left of the right-hand side, if it is wanted and the days keep columns wide enough.
        val curveW = if (wantCurve) (rightW * 0.34f).toInt() else 0
        val curve = if (curveW >= innerH && rightW - curveW >= innerH * 4 * 0.6f) Box(rightLeft, pad, curveW, innerH) else null
        val daysLeft = if (curve != null) curve.right + pad else rightLeft
        val daysW = max(0, w - pad - daysLeft)
        val col = daysW / 4
        val days = List(4) { Box(daysLeft + it * col, pad, col, innerH) }
        val text = Box(restLeft, base.text.y, textW, base.text.h)
        val strip = StripLayout(icon, temperature, tempScale, text, base.rowScale, base.rows, null)
        val footer = if (wantFooter) Box(pad, h - pad - footerH, w - 2 * pad, footerH) else null
        return WideLayout(strip, days, pad, pad + innerH, curve, footer, footerScale)
    }

    /** What one day column holds, top to bottom, sized to its box: scale of the text and the icon's size. */
    class DayColumn(val scale: Int, val iconSize: Int, val labelY: Int, val iconY: Int, val tempY: Int, val popY: Int?)

    fun layoutDayColumn(box: Box, tempText: String, wantPop: Boolean, maxScale: Int = 4): DayColumn {
        val gap = max(1, box.h / 40)
        val textW = max(1, box.w - 2 * gap * 2)
        val rows = if (wantPop) 3 else 2
        var scale = max(1, min(textW / max(1, PixelFont.widthUnits(tempText)), maxScale))
        // the icon takes what the text rows leave, but at least a third of the column
        var icon = box.h - rows * PixelFont.ROWS * scale - (rows + 1) * gap
        while (icon < box.h / 3 && scale > 1) {
            scale--
            icon = box.h - rows * PixelFont.ROWS * scale - (rows + 1) * gap
        }
        icon = icon.coerceIn(8, max(8, min(box.w - 2 * gap, box.h / 2)))
        val total = rows * PixelFont.ROWS * scale + icon + (rows + 1) * gap
        var y = box.y + (box.h - total) / 2 + gap
        val labelY = y
        y += PixelFont.ROWS * scale + gap
        val iconY = y
        y += icon + gap
        val tempY = y
        y += PixelFont.ROWS * scale + gap
        return DayColumn(scale, icon, labelY, iconY, tempY, if (wantPop) y else null)
    }

    // ---------------------------------------------------------------- fitting text

    /** [text] as the font will draw it (accents folded), shortened with ".." until it is at most [maxWidthPx] at [scale]. */
    fun ellipsize(text: String, maxWidthPx: Int, scale: Int): String {
        val clean = PixelFont.sanitize(text).trim()
        if (PixelFont.widthUnits(clean) * scale <= maxWidthPx) return clean
        var s = clean
        while (s.isNotEmpty() && PixelFont.widthUnits("$s..") * scale > maxWidthPx) s = s.dropLast(1)
        return if (s.isEmpty()) "" else "${s.trimEnd()}.."
    }

    /**
     * The first of [wordings] (the same thing, the fullest first) that fits a row [maxWidthPx] wide whole, as the font will
     * draw it, and the largest scale up to [maxScale] it fits at. Only a text with no shorter wording is ever shortened with "..".
     */
    fun fitLine(wordings: List<String>, maxWidthPx: Int, maxScale: Int, minScale: Int = 2): Pair<String, Int> {
        for (scale in listOf(min(minScale, maxScale), 1).distinct()) {
            val line = wordings.map { PixelFont.sanitize(it).trim() }.firstOrNull { PixelFont.widthUnits(it) * scale <= maxWidthPx } ?: continue
            return line to rowScale(listOf(line), maxWidthPx, maxScale, scale)
        }
        return ellipsize(wordings.lastOrNull().orEmpty(), maxWidthPx, 1) to 1
    }

    /**
     * The scale for rows of [texts] in a block [maxWidthPx] wide: the largest up to [maxScale] at
     * which the longest fits whole, but not below [minScale], where the rest is shortened instead.
     */
    fun rowScale(texts: List<String>, maxWidthPx: Int, maxScale: Int, minScale: Int = 2): Int {
        val floor = min(minScale, maxScale)
        for (s in maxScale downTo floor) {
            if (texts.all { PixelFont.widthUnits(PixelFont.sanitize(it).trim()) * s <= maxWidthPx }) return s
        }
        return max(1, floor)
    }

    /** Draws [bitmap] into [box], centred and without scaling. */
    fun drawCentred(canvas: Canvas, bitmap: Bitmap, box: Box) {
        canvas.drawBitmap(bitmap, (box.x + (box.w - bitmap.width) / 2).toFloat(), (box.y + (box.h - bitmap.height) / 2).toFloat(), null)
    }
}
