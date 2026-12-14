package org.example.nowplayingbridge

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Where the extension's buttons arrive. Each message to Kav carries a PendingIntent to this receiver; the extension fires
 * it with a command ("play", "pause", "toggle", "next", "previous") and the pairing code. A PendingIntent works without
 * Kav needing to see this app, and the receiver isn't open to other apps. The command goes to the playing app the way a
 * proper remote does (MediaController.transportControls), which music apps honour.
 */
class ControlReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.getStringExtra("token") != Settings(context).token) return
        val cmd = intent.getStringExtra("cmd") ?: return
        val listener = NowPlayingListener.instance
        if (listener != null) listener.command(cmd) else Bridge.lastError = "Notification access is off, so the buttons can't reach the music app."
    }

    companion object {
        const val ACTION = "org.example.nowplayingbridge.CONTROL"
    }
}
