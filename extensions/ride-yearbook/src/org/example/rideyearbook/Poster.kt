package org.example.rideyearbook

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils

/** The picture to share: one card of the year's big numbers, drawn with Android's canvas, 1080 by 1350. */
object Poster {
    private const val W = 1080
    private const val H = 1920

    private fun layout(text: String, size: Float, bold: Boolean, color: Int, width: Int, maxLines: Int = 2): StaticLayout {
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, p, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
    }

    /** Draws centered text with its top at [y]; answers the y below it. */
    private fun line(c: Canvas, text: String, size: Float, bold: Boolean, color: Int, y: Float, maxLines: Int = 2, pad: Int = 90): Float {
        val l = layout(text, size, bold, color, W - 2 * pad, maxLines)
        c.save()
        c.translate(pad.toFloat(), y)
        l.draw(c)
        c.restore()
        return y + l.height
    }

    fun draw(l: L, s: Stats, showPersonality: Boolean = true, showTopStops: Boolean = true): Bitmap {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val white = Color.WHITE
        val soft = Color.argb(215, 255, 255, 255)

        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, W.toFloat(), H.toFloat(), intArrayOf(0xFF2B1055.toInt(), 0xFF8E3A7A.toInt(), 0xFFFF8A5B.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), bg)

        val year = s.year?.toString() ?: l.t("All time", "מאז ומתמיד")
        var y = 90f
        y = line(c, l.t("RIDE YEARBOOK", "שנה בנסיעות"), 34f, true, soft, y, 1)
        y = line(c, year, 120f, true, white, y + 6f, 1)
        y = line(c, l.count(s.rides), 230f, true, white, y + 4f, 1)
        y = line(c, if (s.rides == 1) l.t("ride", "נסיעה") else l.t("rides", "נסיעות"), 52f, false, soft, y - 24f, 1)

        // The three numbers in a frosted band.
        val band = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(48, 255, 255, 255) }
        val top = y + 52f
        c.drawRoundRect(RectF(70f, top, W - 70f, top + 200f), 36f, 36f, band)
        val cols = listOf(
            l.km(s.metres) to l.t("km on board", "ק״מ על הקו"),
            l.hours(s.seconds) to l.t("hours", "שעות"),
            l.count(s.distinctLines) to l.t("lines", "קווים"),
        )
        val colW = (W - 140) / 3
        for ((i, col) in cols.withIndex()) {
            val x = 70 + i * colW
            val lay1 = layout(col.first, 74f, true, white, colW - 20, 1)
            val lay2 = layout(col.second, 30f, false, soft, colW - 20, 1)
            c.save(); c.translate(x + 10f, top + 28f); lay1.draw(c); c.restore()
            c.save(); c.translate(x + 10f, top + 28f + lay1.height + 6f); lay2.draw(c); c.restore()
        }
        y = top + 200f + 52f

        // The top line, big.
        val tl = s.topLine
        if (tl != null) {
            y = line(c, l.t("Top line", "הקו המוביל"), 34f, false, soft, y, 1)
            y = line(c, tl.number, 150f, true, white, y, 1)
            y = line(c, l.t("${l.count(tl.rides)} rides · ${l.km(tl.metres)} km", "${l.count(tl.rides)} נסיעות · ${l.km(tl.metres)} ק״מ"), 36f, false, soft, y - 10f, 1)
        }
        y += 34f
        if (showTopStops) s.stops.firstOrNull()?.let {
            y = line(c, l.t("Top stop: ${it.first}", "תחנה מובילה: ${it.first}"), 40f, true, white, y, 2)
        }
        s.streak?.let {
            if (it.days >= 2) y = line(c, l.t("Longest streak: ${it.days} days in a row", "רצף הכי ארוך: ${it.days} ימים ברצף"), 36f, false, soft, y + 8f, 1)
        }

        // The rider in a few words, in a pill at the bottom.
        if (showPersonality) {
            val label = StatsMaker.personality(s, l)
            val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = white }
            val pl = layout(label, 52f, true, 0xFF2B1055.toInt(), W - 260, 1)
            val pillTop = maxOf(y + 36f, H - 300f)
            c.drawRoundRect(RectF(110f, pillTop, W - 110f, pillTop + pl.height + 56f), 60f, 60f, pill)
            c.save(); c.translate(130f, pillTop + 28f); pl.draw(c); c.restore()
        }
        line(c, l.t("Counted on my phone", "נספר בטלפון שלי"), 28f, false, Color.argb(170, 255, 255, 255), H - 100f, 1)
        return bmp
    }

    /** Saves the picture to the gallery (Pictures/Ride Yearbook). Android 10 and later; null on an older Android. */
    fun save(context: Context, bmp: Bitmap, name: String): Uri? {
        if (Build.VERSION.SDK_INT < 29) return null
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$name.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Ride Yearbook")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        try {
            resolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            return null
        }
        return uri
    }

    /** Android's share sheet, with the picture when there is one, and always the words. */
    fun share(context: Context, uri: Uri?, text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            putExtra(Intent.EXTRA_TEXT, text)
            if (uri != null) {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                type = "text/plain"
            }
        }
        val chooser = Intent.createChooser(send, null).apply {
            if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
