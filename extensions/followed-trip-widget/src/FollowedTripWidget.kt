package org.gav.extensions.followedtrip

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kav.kavapp.api.Kav
import kav.kavapp.api.KavExtension

class FollowedTripWidget : KavExtension {
    private lateinit var kav: Kav
    private lateinit var prefs: android.content.SharedPreferences

    override fun start(kav: Kav) {
        this.kav = kav
        prefs = kav.context().getSharedPreferences("followed-trip-widget", Context.MODE_PRIVATE)

        kav.widget("followed", object : Kav.Widget {
            override fun content(args: String): String {
                val saved = prefs.getString(KEY_EVENT, null)
                if (saved.isNullOrBlank()) {
                    return JSONObject()
                        .put("title", "No followed trip")
                        .put("rows", JSONArray())
                        .put("empty", "Start a trip in Kav and enable Follow your trips")
                        .put("note", "Tap to open Kav").toString()
                }
                return try {
                    buildWidget(JSONObject(saved))
                } catch (t: Throwable) {
                    JSONObject().put("title", "Followed trip").put("rows", JSONArray())
                        .put("empty", "Trip details are not available yet").toString()
                }
            }

            override fun tapped(tap: String) {
                // With no custom root action, Kav opens normally when the widget is tapped.
            }
        })

        kav.onTrip { raw ->
            try {
                val event = JSONObject(raw)
                if (event.optString("event") == "end") {
                    prefs.edit().remove(KEY_EVENT).apply()
                } else {
                    prefs.edit().putString(KEY_EVENT, event.toString()).apply()
                }
                kav.refreshWidget("followed")
            } catch (t: Throwable) {
                kav.log("Followed Trip Widget update failed: ${t.message}")
            }
        }
    }

    private fun buildWidget(event: JSONObject): String {
        val trip = event.optJSONObject("trip") ?: JSONObject()
        val step = event.optJSONObject("step") ?: JSONObject()
        val steps = event.optJSONArray("steps") ?: JSONArray()
        val index = step.optInt("index", -1)
        val kind = step.optString("kind", "trip")
        val from = event.optString("from", "")
        val to = event.optString("to", "")
        val destination = if (to.isNotBlank()) to else "Your destination"
        val route = if (from.isNotBlank()) "$from → $destination" else destination
        val eta = event.optLong("eta", trip.optLong("arr", 0L))
        val etaText = if (eta > 0L) {
            val clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(eta * 1000L))
            val mins = ((eta * 1000L - System.currentTimeMillis()) / 60000L).toInt()
            if (mins >= 0) "Arrives $clock · about $mins min" else "Arrived around $clock"
        } else "Arrival time updating"

        val leg = step.optJSONObject("leg")
        val line = leg?.optString("lineNumber", "")?.takeIf { it.isNotBlank() }
            ?: step.optString("line", "")
        val place = step.optString("place", "")
        val currentTitle = when (kind) {
            "ride" -> if (line.isNotBlank()) "On line $line" else "On your ride"
            "wait" -> if (line.isNotBlank()) "Waiting for line $line" else "Waiting for your ride"
            "walk" -> "Walking"
            "arrive" -> "Arriving"
            "start" -> "Starting your trip"
            else -> kind.replaceFirstChar { it.titlecase(Locale.getDefault()) }
        }

        val rows = JSONArray()
        rows.put(JSONObject().put("icon", "map").put("title", route).put("subtitle", etaText))
        val current = JSONObject().put("title", currentTitle)
            .put("subtitle", if (place.isNotBlank()) place else "Current step")
            .put("value", "NOW")
        if ((kind == "ride" || kind == "wait") && line.isNotBlank()) current.put("line", line)
        else current.put("icon", if (kind == "walk") "walk" else "bus")
        rows.put(current)

        val nextIndex = index + 1
        if (nextIndex >= 0 && nextIndex < steps.length()) {
            val next = steps.optJSONObject(nextIndex)
            if (next != null) {
                val nk = next.optString("kind", "")
                val nl = next.optString("line", "")
                val np = next.optString("place", "")
                val nt = when (nk) {
                    "ride" -> if (nl.isNotBlank()) "Next: line $nl" else "Next: ride"
                    "wait" -> if (nl.isNotBlank()) "Next: wait for $nl" else "Next: wait"
                    "walk" -> "Next: walk"
                    "arrive" -> "Destination"
                    else -> "Next step"
                }
                rows.put(JSONObject().put("icon", if (nk == "walk") "walk" else "bus")
                    .put("title", nt).put("subtitle", np))
            }
        }

        val count = step.optInt("count", steps.length())
        val progress = if (count > 0) "Step ${index + 1} of $count" else "Trip in progress"
        return JSONObject().put("title", "Followed trip").put("rows", rows)
            .put("note", progress).put("empty", "No trip is currently being followed").toString()
    }

    companion object {
        private const val KEY_EVENT = "latest_event"
    }
}
