package org.example.rideyearbook

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

/** A row of bars with a small label under each (a blank label draws none), in colors the screen gives it. */
class BarsView(
    context: Context,
    private val values: IntArray,
    private val labels: List<String>,
    private val barColor: Int,
    private val dimColor: Int,
    private val textColor: Int,
    private val textPx: Float,
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = context.resources.displayMetrics.density

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (132 * density).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val n = values.size
        if (n == 0) return
        val max = Math.max(1, values.maxOrNull() ?: 1)
        val labelH = textPx * 1.6f
        val chartH = height - labelH
        val slot = width.toFloat() / n
        val barW = slot * 0.62f
        paint.textSize = textPx
        paint.textAlign = Paint.Align.CENTER
        for (i in 0 until n) {
            val cx = slot * i + slot / 2
            val h = if (values[i] == 0) 3 * density else Math.max(3 * density, chartH * values[i] / max)
            paint.color = if (values[i] == max && max > 0) barColor else dimColor
            val r = RectF(cx - barW / 2, chartH - h, cx + barW / 2, chartH)
            canvas.drawRoundRect(r, barW / 4, barW / 4, paint)
            if (labels.getOrNull(i)?.isNotEmpty() == true) {
                paint.color = textColor
                canvas.drawText(labels[i], cx, height - labelH * 0.25f, paint)
            }
        }
    }
}
