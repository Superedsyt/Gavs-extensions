package org.example.tripmusic

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent

/**
 * Presses the buttons. With the Now Playing Bridge app running, the command goes to it (through the PendingIntent it
 * sent) and it calls the music app's own transport controls, which music apps honour. Without it, the media key is
 * dispatched, as a headset would, which Android may not route from Kav to the music app. Volume is changed directly.
 */
class Control(private val context: Context, private val token: () -> String) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val main = Handler(Looper.getMainLooper())

    private fun key(code: Int) {
        val now = SystemClock.uptimeMillis()
        fun event(action: Int, at: Long) = KeyEvent(
            now, at, action, code, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, KeyEvent.FLAG_FROM_SYSTEM, InputDevice.SOURCE_KEYBOARD,
        )
        audio.dispatchMediaKeyEvent(event(KeyEvent.ACTION_DOWN, now))
        main.postDelayed({ audio.dispatchMediaKeyEvent(event(KeyEvent.ACTION_UP, SystemClock.uptimeMillis())) }, 40)
    }

    private fun command(cmd: String, keyCode: Int) {
        val n = NowPlaying.current
        val pi = NowPlaying.control
        if (pi != null && n != null && n.fresh()) {
            try {
                pi.send(context, 0, Intent().putExtra("token", token()).putExtra("cmd", cmd))
                return
            } catch (e: PendingIntent.CanceledException) {
                // The bridge was reinstalled: fall back until its next message brings a new one.
            }
        }
        key(keyCode)
    }

    fun toggle() = command("toggle", KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    fun play() = command("play", KeyEvent.KEYCODE_MEDIA_PLAY)
    fun pause() = command("pause", KeyEvent.KEYCODE_MEDIA_PAUSE)
    fun next() = command("next", KeyEvent.KEYCODE_MEDIA_NEXT)
    fun previous() = command("previous", KeyEvent.KEYCODE_MEDIA_PREVIOUS)

    fun volumeUp() = audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
    fun volumeDown() = audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)

    /** Whether music is playing: what the bridge says when it is sending, else what Android says. */
    fun isPlaying(): Boolean {
        val n = NowPlaying.current
        return if (n != null && n.fresh() && n.hasSong) n.playing else audio.isMusicActive
    }
}
