package org.example.speakboard

import android.content.Context
import android.view.View
import kav.kavapp.api.Kav
import kav.kavapp.api.KavExtension
import org.json.JSONObject
import java.util.concurrent.Executors

class SpeakBoard : KavExtension {
    private val pool = Executors.newSingleThreadExecutor { r -> Thread(r, "speak-board").apply { isDaemon = true } }
    private val autoSaid = HashMap<String, Long>()

    override fun start(kav: Kav) {
        val l = L(kav.locale() == "he")
        val speaker = Speaker(kav.context(), l)

        fun settings(): JSONObject = try { JSONObject(kav.settings()) } catch (e: Exception) { JSONObject() }

        /** Asks Kav for the board (off the main thread), then speaks it. */
        fun read(context: Context, stop: String, name: String) {
            pool.execute {
                try {
                    val s = settings()
                    val limit = Math.max(s.optInt("count", 3) * 3, 10)
                    val answer = kav.departures(JSONObject().put("stop", stop).put("limit", limit).toString())
                    val deps = answer?.let { org.json.JSONArray(it) }
                    val text = if (answer == null) {
                        l.t("I couldn't get this stop's departures.", "לא הצלחתי להביא את היציאות מהתחנה.")
                    } else {
                        Board.sentence(deps, System.currentTimeMillis() / 1000, name, s.optInt("count", 3), s.optBoolean("say_stop", true), s.optBoolean("platform", true), l)
                    }
                    speaker.speak(text, s.optInt("rate", 100)) { problem -> kav.log("speech: $problem") }
                } catch (t: Throwable) {
                    kav.log("read failed: $t")
                }
            }
        }

        kav.card("stop") { context, about ->
            try {
                val o = JSONObject(about)
                val stop = o.str("stop")
                val name = o.str("name")
                if (stop.isEmpty()) return@card null
                val ui = kav.ui()
                // With "start by itself" on, a board that opens is read once, not each time its card is made again.
                if (settings().optBoolean("auto", false)) {
                    val last = autoSaid[stop] ?: 0L
                    if (System.currentTimeMillis() - last > 120_000) {
                        autoSaid[stop] = System.currentTimeMillis()
                        read(context, stop, name)
                    }
                }
                val row: View = ui.row(
                    context, "clock", l.t("Listen to departures", "האזנה ליציאות"),
                    l.t("Reads the next ones aloud. Tap again to stop.", "מקריא את הבאות בקול. הקישו שוב כדי לעצור."),
                ) {
                    if (speaker.speaking) speaker.stop() else read(context, stop, name)
                }
                ui.card(context, row)
            } catch (t: Throwable) {
                kav.log("card failed: $t")
                null
            }
        }
        kav.log("Speak the Board started")
    }
}
