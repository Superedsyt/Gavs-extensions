package org.example.tripmusic

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import kav.kavapp.api.Kav

/** What goes in Kav: the song line (when the bridge app is sending) over a row of music buttons. */
class MusicBar(private val kav: Kav, private val control: Control, private val song: SongView, private val l: L) {
    private val main = Handler(Looper.getMainLooper())

    fun create(context: Context): View {
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        song.create(context)?.let { col.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)) }
        col.addView(buttons(context))
        return col
    }

    /** Previous, play or pause, next, volume down and up. */
    private fun buttons(context: Context): View {
        val density = context.resources.displayMetrics.density
        val color = kav.ui().color("text")
        val glyph = (26 * density).toInt()
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR // media buttons keep their order in Hebrew too
        }

        fun button(g: Glyph, label: String, action: (ImageView) -> Unit): ImageView {
            val v = ImageView(context).apply {
                setImageBitmap(Glyphs.bitmap(g, glyph, color))
                scaleType = ImageView.ScaleType.CENTER
                contentDescription = label
                isClickable = true
                minimumHeight = (48 * density).toInt()
                setOnClickListener {
                    it.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                    try {
                        action(this)
                    } catch (t: Throwable) {
                        kav.log("music control failed: $t")
                    }
                }
            }
            row.addView(v, LinearLayout.LayoutParams(0, (48 * density).toInt(), 1f))
            return v
        }

        button(Glyph.PREVIOUS, l.t("Previous", "הקודם")) { control.previous() }
        button(if (control.isPlaying()) Glyph.PAUSE else Glyph.PLAY, l.t("Play or pause", "ניגון או השהיה")) { self ->
            control.toggle()
            // Android takes a moment to start or stop: look again, then show the other picture.
            main.postDelayed({
                val playing = control.isPlaying()
                self.setImageBitmap(Glyphs.bitmap(if (playing) Glyph.PAUSE else Glyph.PLAY, glyph, color))
            }, 800)
        }
        button(Glyph.NEXT, l.t("Next", "הבא")) { control.next() }
        button(Glyph.VOLUME_DOWN, l.t("Volume down", "הנמכת עוצמה")) { control.volumeDown() }
        button(Glyph.VOLUME_UP, l.t("Volume up", "הגברת עוצמה")) { control.volumeUp() }
        return row
    }
}
