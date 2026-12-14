package org.example.nowplayingbridge

import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/**
 * Sends what is playing to the Kav app, as one broadcast aimed at that app alone (so no other app gets it), with the
 * pairing code. Also remembers the last thing sent, for the screen of this app.
 */
object Bridge {
    const val ACTION = "org.example.nowplayingbridge.NOW_PLAYING"

    @Volatile var last: Snapshot = Snapshot.nothing()
    @Volatile var lastSentAt: Long = 0
    @Volatile var lastError: String = ""

    private fun controlIntent(context: Context): PendingIntent {
        val explicit = Intent(context, ControlReceiver::class.java).setAction(ControlReceiver.ACTION)
        return PendingIntent.getBroadcast(context, 1, explicit, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
    }

    fun send(context: Context, s: Snapshot) {
        last = s
        val settings = Settings(context)
        val kav = settings.kavPackage
        if (kav.isEmpty()) {
            lastError = "Choose the Kav app first."
            return
        }
        val intent = Intent(ACTION).apply {
            setPackage(kav)
            putExtra("token", settings.token)
            putExtra("pkg", s.pkg)
            putExtra("title", s.title)
            putExtra("artist", s.artist)
            putExtra("album", s.album)
            putExtra("duration", s.durationMs)
            putExtra("position", s.positionMs)
            putExtra("positionAt", s.positionAt)
            putExtra("speed", s.speed)
            putExtra("state", s.state)
            putExtra("trackKey", s.trackKey)
            putExtra("sentAt", System.currentTimeMillis())
            if (s.art != null && settings.sendArt) putExtra("art", s.art)
            // The way back: the extension fires this to press play, next and so on. Explicit and aimed at this app only.
            putExtra("control", controlIntent(context))
        }
        try {
            context.sendBroadcast(intent)
            lastSentAt = System.currentTimeMillis()
            lastError = ""
        } catch (e: Exception) {
            lastError = e.toString()
        }
    }
}
