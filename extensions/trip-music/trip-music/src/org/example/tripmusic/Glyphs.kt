package org.example.tripmusic

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path

enum class Glyph { PREVIOUS, PLAY, PAUSE, NEXT, VOLUME_DOWN, VOLUME_UP }

/** The button pictures, drawn on a 24-unit grid, in the color given (so they follow Kav's theme). */
object Glyphs {
    fun bitmap(g: Glyph, px: Int, color: Int): Bitmap {
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val k = px / 24f
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = 2f * k; strokeCap = Paint.Cap.ROUND }

        fun triangle(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
            c.drawPath(Path().apply { moveTo(x1 * k, y1 * k); lineTo(x2 * k, y2 * k); lineTo(x3 * k, y3 * k); close() }, fill)
        }
        fun bar(l: Float, t: Float, r: Float, b: Float) = c.drawRoundRect(l * k, t * k, r * k, b * k, k, k, fill)
        fun speaker() {
            bar(3f, 9f, 7f, 15f)
            triangle(7f, 9f, 13f, 4.5f, 13f, 19.5f)
            triangle(7f, 15f, 13f, 19.5f, 7f, 9f)
        }

        when (g) {
            Glyph.PLAY -> triangle(7f, 4f, 7f, 20f, 20f, 12f)
            Glyph.PAUSE -> { bar(6f, 4f, 10f, 20f); bar(14f, 4f, 18f, 20f) }
            Glyph.NEXT -> { triangle(5f, 5f, 5f, 19f, 16f, 12f); bar(17f, 5f, 20f, 19f) }
            Glyph.PREVIOUS -> { triangle(19f, 5f, 19f, 19f, 8f, 12f); bar(4f, 5f, 7f, 19f) }
            Glyph.VOLUME_DOWN -> { speaker(); c.drawLine(16f * k, 12f * k, 21f * k, 12f * k, line) }
            Glyph.VOLUME_UP -> {
                speaker()
                c.drawLine(16f * k, 12f * k, 21f * k, 12f * k, line)
                c.drawLine(18.5f * k, 9.5f * k, 18.5f * k, 14.5f * k, line)
            }
        }
        return bmp
    }
}
