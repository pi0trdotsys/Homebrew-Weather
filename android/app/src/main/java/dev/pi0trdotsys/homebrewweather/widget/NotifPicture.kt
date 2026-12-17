package dev.pi0trdotsys.homebrewweather.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.content.ContextCompat

/**
 * The big picture of an expanded alert: a dim terminal screen with the phenomenon's icon on the left and its key figure
 * ("-3°", "68 km/h") in the pixel font on the right. Drawn, not downloaded: no network, no files.
 */
object NotifPicture {

    const val WIDTH = 720
    const val HEIGHT = 360

    private const val BG = 0xFF040904.toInt()
    private const val SCAN = 0x14000000

    fun render(context: Context, iconRes: Int, figure: String, color: Int = 0xFF33FF66.toInt()): Bitmap {
        val bmp = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(BG)
        val scan = Paint().apply { this.color = SCAN }
        var y = 0
        while (y < HEIGHT) { c.drawRect(0f, y.toFloat(), WIDTH.toFloat(), (y + 2).toFloat(), scan); y += 4 }
        val border = Paint().apply { this.color = color and 0x00FFFFFF or 0x66000000; style = Paint.Style.STROKE; strokeWidth = 4f }
        c.drawRect(8f, 8f, (WIDTH - 8).toFloat(), (HEIGHT - 8).toFloat(), border)
        ContextCompat.getDrawable(context, iconRes)?.mutate()?.let { d ->
            d.setTint(color)
            d.setBounds(40, 60, 260, 280)
            d.draw(c)
        }
        val text = PixelFont.sanitize(figure)
        val scale = PixelFont.fitScale(text, WIDTH - 300 - 40, 168).coerceAtLeast(2)
        val w = PixelFont.widthUnits(text) * scale
        PixelFont.draw(c, text, 300 + (WIDTH - 340 - w) / 2, (HEIGHT - 7 * scale) / 2, color, scale)
        return bmp
    }
}
