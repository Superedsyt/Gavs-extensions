package org.example.nowplayingbridge

import android.content.ComponentName
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.AudioManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.view.KeyEvent
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService

/**
 * Android's only door to what other apps are playing: a notification listener, which the user turns on in Settings. It
 * does not read notifications; it uses the access to list the active media sessions, and watches them for a new song, a
 * pause, a seek. Each change is sent on, and the position is sent again every 15 seconds so that the other end stays right.
 */
class NowPlayingListener : NotificationListenerService() {
    private val handler = Handler(Looper.getMainLooper())
    private var manager: MediaSessionManager? = null
    private val component by lazy { ComponentName(this, NowPlayingListener::class.java) }
    private val attached = HashMap<MediaController, MediaController.Callback>()

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { list -> attach(list ?: emptyList()) }

    private val push = Runnable { sendNow() }
    private val heartbeat = object : Runnable {
        override fun run() {
            sendNow()
            handler.postDelayed(this, 15_000)
        }
    }

    override fun onListenerConnected() {
        instance = this
        val m = getSystemService(MediaSessionManager::class.java)
        manager = m
        try {
            m.addOnActiveSessionsChangedListener(sessionsChanged, component, handler)
            attach(m.getActiveSessions(component))
        } catch (e: SecurityException) {
            Bridge.lastError = "Notification access is off."
        }
        handler.removeCallbacks(heartbeat)
        handler.post(heartbeat)
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
        handler.removeCallbacks(heartbeat)
        handler.removeCallbacks(push)
        try { manager?.removeOnActiveSessionsChangedListener(sessionsChanged) } catch (e: Exception) { }
        for ((c, cb) in attached) c.unregisterCallback(cb)
        attached.clear()
    }

    private fun attach(list: List<MediaController>) {
        for ((c, cb) in attached) c.unregisterCallback(cb)
        attached.clear()
        for (c in list) {
            val cb = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: android.media.MediaMetadata?) = schedule()
                override fun onPlaybackStateChanged(state: PlaybackState?) = schedule()
                override fun onSessionDestroyed() = schedule()
            }
            c.registerCallback(cb, handler)
            attached[c] = cb
        }
        schedule()
    }

    /** Changes often come in bunches (a new song changes both its details and its state): send once, a moment later. */
    private fun schedule() {
        handler.removeCallbacks(push)
        handler.postDelayed(push, 250)
    }

    /** The session to report: one that is playing, else the first with a song. */
    private fun best(): MediaController? {
        val all = attached.keys
        return all.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: all.firstOrNull { it.metadata != null }
    }

    /** A button pressed in Kav: do it on the playing app's session, the way a remote does. */
    fun command(cmd: String) {
        handler.post {
            try {
                val c = best()
                if (c == null) {
                    keyFallback(cmd)
                } else {
                    val t = c.transportControls
                    when (cmd) {
                        "play" -> t.play()
                        "pause" -> t.pause()
                        "toggle" -> if (c.playbackState?.state == PlaybackState.STATE_PLAYING) t.pause() else t.play()
                        "next" -> t.skipToNext()
                        "previous" -> t.skipToPrevious()
                    }
                }
                schedule()
            } catch (t: Throwable) {
                Bridge.lastError = t.toString()
            }
        }
    }

    /** With no session to talk to, press the media key, as a headset would. */
    private fun keyFallback(cmd: String) {
        val code = when (cmd) {
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        val audio = getSystemService(AudioManager::class.java)
        val now = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(now, now + 40, KeyEvent.ACTION_UP, code, 0))
    }

    private fun sendNow() {
        try {
            val c = best()
            val snap = if (c == null) Snapshot.nothing() else Snapshot.of(c, Settings(this).sendArt)
            Bridge.send(this, snap)
        } catch (t: Throwable) {
            Bridge.lastError = t.toString()
        }
    }

    companion object {
        /** The running listener, for the receiver that takes commands. Null while notification access is off. */
        @Volatile var instance: NowPlayingListener? = null
    }
}
