package org.example.tripmusic

import kav.kavapp.api.Kav
import kav.kavapp.api.KavExtension
import org.json.JSONObject

class TripMusic : KavExtension {
    override fun start(kav: Kav) {
        val l = L(kav.locale() == "he")
        val control = Control(kav.context()) {
            try { JSONObject(kav.settings()).optString("token").trim() } catch (e: Exception) { "" }
        }
        val bar = MusicBar(kav, control, SongView(kav, l), l)
        val auto = Auto(kav, control)

        fun on(key: String): Boolean = try { JSONObject(kav.settings()).optBoolean(key, true) } catch (e: Exception) { true }

        // The bar under navigation's step dots (it sits on Kav's own glass card there), and under the trip card on Home.
        kav.part("nav.banner", "after") { context, _ ->
            try {
                if (on("show_banner")) bar.create(context) else null
            } catch (t: Throwable) {
                kav.log("banner failed: $t")
                null
            }
        }
        kav.part("home.journey", "after") { context, _ ->
            try {
                if (on("show_home")) kav.ui().card(context, bar.create(context)) else null
            } catch (t: Throwable) {
                kav.log("home failed: $t")
                null
            }
        }
        kav.onSettings {
            // Kav asks for the parts' views again the next time they show; a pause already set is checked when it rings.
        }

        // Pause before the stop, and play again at the end: both opt-in. The alarm listener first.
        kav.onAlarm { id ->
            try {
                if (id == "pause") auto.onAlarm()
            } catch (t: Throwable) {
                kav.log("alarm failed: $t")
            }
        }
        kav.onTrip { event ->
            try {
                auto.onEvent(event)
            } catch (t: Throwable) {
                kav.log("trip event failed: $t")
            }
        }

        // The Now Playing Bridge app (a separate app) sends the song and where in it you are: only a message with the pairing
        // code set in this extension's settings is believed. A new song, or play and pause, refreshes the widget.
        NowPlaying.start(kav.context(), { try { org.json.JSONObject(kav.settings()).optString("token").trim() } catch (e: Exception) { "" } }) { kav.log(it) }
        var lastKey = ""
        var lastState = -1
        NowPlaying.listen {
            val n = NowPlaying.current
            if (n != null && (n.trackKey != lastKey || n.state != lastState)) {
                lastKey = n.trackKey
                lastState = n.state
                kav.refreshWidget("music")
            }
        }

        kav.widget("music", MusicWidget(kav, control, l))
        kav.log("Trip Music started")
    }
}
