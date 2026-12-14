package org.example.tripmusic

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import java.util.concurrent.CopyOnWriteArrayList

/** What the music app is playing, as the Now Playing Bridge app last said. */
class Now(
    val pkg: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val positionMs: Long,
    /** Wall-clock ms at which [positionMs] was true. */
    val positionAt: Long,
    val speed: Float,
    val state: Int,
    val trackKey: String,
    val art: ByteArray?,
    val receivedAt: Long,
) {
    val playing: Boolean get() = state == 3
    val hasSong: Boolean get() = title.isNotEmpty()

    /** Where in the song it is now: the position the bridge sent, moved on by the time that has passed while it plays. */
    fun positionNow(): Long {
        val p = if (playing) positionMs + ((System.currentTimeMillis() - positionAt) * speed).toLong() else positionMs
        return if (durationMs > 0) Math.min(Math.max(0L, p), durationMs) else Math.max(0L, p)
    }

    /** The bridge sends every 15 seconds; two minutes of silence means it isn't running. */
    fun fresh(): Boolean = System.currentTimeMillis() - receivedAt < 120_000
}

/**
 * Receives the bridge app's broadcasts (it sends them to Kav's package alone). Only a message with the pairing code the
 * rider put in this extension's settings is believed.
 */
object NowPlaying {
    const val ACTION = "org.example.nowplayingbridge.NOW_PLAYING"

    @Volatile var current: Now? = null

    /** The bridge's way back (a PendingIntent it sent with its last message): fired with a command to press a button. */
    @Volatile var control: PendingIntent? = null
    private var registered = false
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    fun listen(f: () -> Unit) { listeners.add(f) }

    @Synchronized
    fun start(context: Context, token: () -> String, log: (String) -> Unit) {
        if (registered) return
        registered = true
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                try {
                    handle(i, token())
                } catch (t: Throwable) {
                    log("bridge message failed: $t")
                }
            }
        }
        val filter = IntentFilter(ACTION)
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        else context.registerReceiver(receiver, filter)
    }

    private fun handle(i: Intent, token: String) {
        if (token.isEmpty() || i.getStringExtra("token") != token) return
        val prev = current
        val key = i.getStringExtra("trackKey") ?: ""
        val sent = i.getByteArrayExtra("art")
        val art = when {
            sent != null && sent.size <= 60_000 -> sent
            prev != null && prev.trackKey == key -> prev.art
            else -> null
        }
        val back: PendingIntent? = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra("control", PendingIntent::class.java) else {
            @Suppress("DEPRECATION") i.getParcelableExtra("control")
        }
        if (back != null) control = back
        current = Now(
            pkg = (i.getStringExtra("pkg") ?: "").take(120),
            title = (i.getStringExtra("title") ?: "").take(200),
            artist = (i.getStringExtra("artist") ?: "").take(200),
            album = (i.getStringExtra("album") ?: "").take(200),
            durationMs = i.getLongExtra("duration", 0L),
            positionMs = i.getLongExtra("position", 0L),
            positionAt = i.getLongExtra("positionAt", System.currentTimeMillis()),
            speed = i.getFloatExtra("speed", 1f),
            state = i.getIntExtra("state", 0),
            trackKey = key,
            art = art,
            receivedAt = System.currentTimeMillis(),
        )
        for (f in listeners) f()
    }
}
