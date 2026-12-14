package org.example.tripmusic

import kav.kavapp.api.Kav
import org.json.JSONObject

/**
 * The two things it does by itself, both off until the rider switches them on: pause the music a little before the
 * stop they get off at (so they hear it), and play again when the trip arrives, but only if it was this that paused it.
 * Kav tells it each step of the followed trip; one Android alarm ("pause") is set for the moment to pause.
 */
class Auto(private val kav: Kav, private val control: Control) {
    private var tripKey = ""
    private var armed = ""          // "<trip>|<step>" the alarm is set for
    private var pausedByUs = false

    private fun settings(): JSONObject = try { JSONObject(kav.settings()) } catch (e: Exception) { JSONObject() }

    @Synchronized
    fun onEvent(text: String) {
        val e = JSONObject(text)
        val s = settings()
        e.optJSONObject("trip")?.let { tripKey = it.optLong("dep").toString() }
        when (e.optString("event")) {
            "start" -> { armed = ""; pausedByUs = false }
            "end" -> {
                kav.alarm("pause", 0)
                armed = ""
                if (e.optString("reason") == "arrived" && s.optBoolean("resume_end", false) && pausedByUs) control.play()
                pausedByUs = false
            }
            else -> {
                val step = e.optJSONObject("step") ?: return
                if (!s.optBoolean("pause_before", false) || step.optString("kind") != "ride" || step.isNull("alightAt")) return
                val alightAt = step.optLong("alightAt")
                val key = "$tripKey|${step.optInt("index")}"
                val at = (alightAt - s.optInt("warn", 1) * 60L) * 1000
                // The same alarm again moves it as the estimate moves; once it has rung for this step, it isn't set again.
                if (key != armed || at > System.currentTimeMillis()) {
                    if (at > System.currentTimeMillis()) {
                        armed = key
                        kav.alarm("pause", at)
                    } else if (key != armed) {
                        armed = key
                        pauseNow()
                    }
                }
            }
        }
    }

    /** The alarm rang: the stop is close. */
    @Synchronized
    fun onAlarm() {
        pauseNow()
    }

    private fun pauseNow() {
        if (control.isPlaying()) {
            control.pause()
            pausedByUs = true
        }
    }
}
