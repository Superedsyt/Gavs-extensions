package org.example.tripmusic

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import kav.kavapp.api.Kav
import org.json.JSONObject

fun mmss(ms: Long): String {
    val s = Math.max(0L, ms / 1000)
    return String.format("%d:%02d", s / 60, s % 60)
}

/** The song line: cover, title, artist and a progress bar that moves on while it plays, from what the bridge app sends. */
class SongView(private val kav: Kav, private val l: L) {
    private val main = Handler(Looper.getMainLooper())

    private fun on(): Boolean = try { JSONObject(kav.settings()).optBoolean("show_song", true) } catch (e: Exception) { true }

    /** Null when there's nothing to show: switched off, no bridge, or nothing playing. */
    fun create(context: Context): View? {
        val first = NowPlaying.current
        if (!on() || first == null || !first.fresh() || !first.hasSong) return null
        val ui = kav.ui()
        val density = context.resources.displayMetrics.density
        fun px(dp: Float) = (dp * density).toInt()

        val art = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP; visibility = View.GONE }
        val title = TextView(context).apply {
            textSize = 16f; setTextColor(ui.color("text")); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val artist = TextView(context).apply { textSize = 13f; setTextColor(ui.color("textSecondary")); maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        val bar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progressTintList = ColorStateList.valueOf(ui.color("accent"))
            progressBackgroundTintList = ColorStateList.valueOf(ui.color("fillStrong"))
        }
        val time = TextView(context).apply { textSize = 12f; setTextColor(ui.color("textSecondary")); gravity = Gravity.END }

        val text = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(title)
            addView(artist)
            addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(8f)).apply { topMargin = px(6f) })
            addView(time)
        }
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            setPadding(px(4f), px(4f), px(4f), px(4f))
            addView(art, LinearLayout.LayoutParams(px(52f), px(52f)).apply { marginEnd = px(12f) })
            addView(text, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }

        var shownKey = ""
        val tick = object : Runnable {
            override fun run() {
                val n = NowPlaying.current
                if (n != null && n.hasSong) {
                    if (n.trackKey != shownKey) {
                        shownKey = n.trackKey
                        title.text = n.title
                        artist.text = listOf(n.artist, n.album).filter { it.isNotEmpty() }.joinToString(" · ")
                        val bytes = n.art
                        val bmp = if (bytes != null) BitmapFactory.decodeByteArray(bytes, 0, bytes.size) else null
                        if (bmp != null) { art.setImageBitmap(bmp); art.visibility = View.VISIBLE } else art.visibility = View.GONE
                    }
                    val pos = n.positionNow()
                    bar.progress = if (n.durationMs > 0) (pos * 1000 / n.durationMs).toInt() else 0
                    time.text = (if (n.playing) "" else l.t("Paused · ", "מושהה · ")) + mmss(pos) + if (n.durationMs > 0) " / " + mmss(n.durationMs) else ""
                }
                if (root.isAttachedToWindow) main.postDelayed(this, 1000)
            }
        }
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { main.removeCallbacks(tick); main.post(tick) }
            override fun onViewDetachedFromWindow(v: View) { main.removeCallbacks(tick) }
        })
        tick.run()
        return root
    }
}
