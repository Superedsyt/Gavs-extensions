package org.kavext.ghost

import android.content.Context
import android.graphics.Typeface
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import kav.kavapp.api.Kav
import kav.kavapp.api.KavExtension
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date

class GhostBusDetector : KavExtension {
    override fun start(kav: Kav) {
        val prefs = kav.context().getSharedPreferences("ghost_bus_detector_v1", Context.MODE_PRIVATE)
        kav.card("home") { context, _ ->
            val density = context.resources.displayMetrics.density
            fun dp(value: Int) = (value * density).toInt()
            val root = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(14), dp(16), dp(14))
            }
            root.addView(TextView(context).apply {
                text = "Ghost-Bus Detector"
                textSize = 17f
                setTypeface(typeface, Typeface.BOLD)
            })
            root.addView(TextView(context).apply {
                text = "Check a stop's next departure against the live vehicle feed. A warning means suspicious or missing live evidence, not proof that a bus was cancelled."
                textSize = 13f
                setPadding(0, dp(4), 0, dp(8))
            })
            val lineInput = EditText(context).apply {
                hint = "Line number (for example 18)"
                setSingleLine(true)
                setText(prefs.getString("line", "") ?: "")
            }
            val stopInput = EditText(context).apply {
                hint = "Stop code (GTFS stop code)"
                setSingleLine(true)
                setText(prefs.getString("stop_code", "") ?: "")
                inputType = android.text.InputType.TYPE_CLASS_NUMBER
            }
            root.addView(lineInput)
            root.addView(stopInput)
            root.addView(TextView(context).apply { text = "DETECTION SETTINGS"; textSize = 12f; setTypeface(typeface, Typeface.BOLD); setPadding(0, dp(10), 0, dp(3)) })
            val delayInput = EditText(context).apply { hint = "Delay threshold (minutes)"; inputType = android.text.InputType.TYPE_CLASS_NUMBER; setSingleLine(true); setText(prefs.getInt("delay_threshold_min", 10).toString()) }
            val radiusInput = EditText(context).apply { hint = "Vehicle search radius (km)"; inputType = android.text.InputType.TYPE_CLASS_NUMBER; setSingleLine(true); setText(prefs.getInt("search_radius_km", 2).toString()) }
            val vanishedCheck = CheckBox(context).apply { text = "Warn when previously seen vehicles disappear"; isChecked = prefs.getBoolean("warn_disappeared", true) }
            root.addView(delayInput); root.addView(radiusInput); root.addView(vanishedCheck)
            root.addView(Button(context).apply {
                text = "Save detector settings"
                setOnClickListener {
                    val delay = delayInput.text.toString().toIntOrNull()
                    val radius = radiusInput.text.toString().toIntOrNull()
                    if (delay == null || delay !in 3..45) delayInput.error = "Choose 3–45 minutes"
                    else if (radius == null || radius !in 1..10) radiusInput.error = "Choose 1–10 km"
                    else { prefs.edit().putInt("delay_threshold_min", delay).putInt("search_radius_km", radius).putBoolean("warn_disappeared", vanishedCheck.isChecked).apply(); text = "Settings saved" }
                }
            })
            val status = TextView(context).apply {
                text = prefs.getString("last_status", "Enter a line and stop code, then check.")
                textSize = 14f
                setPadding(0, dp(8), 0, dp(8))
            }
            root.addView(status)
            root.addView(Button(context).apply {
                text = "Check live data"
                setOnClickListener {
                    val line = lineInput.text.toString().trim()
                    val stopCode = stopInput.text.toString().trim()
                    if (line.isEmpty() || stopCode.isEmpty()) {
                        status.text = "Enter both a line number and a stop code."
                    } else {
                        prefs.edit().putString("line", line).putString("stop_code", stopCode).apply()
                        status.text = "Checking the timetable and live vehicle feed…"
                        Thread({
                            val message = try { inspect(kav, line, stopCode, prefs) }
                            catch (t: Throwable) { "Couldn't check live data: ${t.message ?: t.javaClass.simpleName}" }
                            prefs.edit().putString("last_status", message).putLong("last_checked", System.currentTimeMillis()).apply()
                            status.post { status.text = message }
                        }, "GhostBusCheck").apply { isDaemon = true }.start()
                    }
                }
            })
            root
        }
    }

    private fun inspect(kav: Kav, line: String, stopCode: String, prefs: android.content.SharedPreferences): String {
        val delayThreshold = prefs.getInt("delay_threshold_min", 10).coerceIn(3, 45)
        val radiusKm = prefs.getInt("search_radius_km", 2).coerceIn(1, 10)
        val radiusMetres = radiusKm * 1000.0
        val warnDisappeared = prefs.getBoolean("warn_disappeared", true)
        val stopQuery = JSONObject().put("code", stopCode).put("limit", 5).toString()
        val stopsRaw = kav.stops(stopQuery) ?: return "Kav's timetable isn't ready yet. Try again after it loads."
        val stops = JSONArray(stopsRaw)
        var selected: JSONObject? = null
        for (i in 0 until stops.length()) {
            val item = stops.optJSONObject(i) ?: continue
            if (item.optString("code") == stopCode || item.optString("stop").endsWith("/$stopCode")) {
                selected = item
                break
            }
        }
        val stop = selected ?: return "Stop $stopCode wasn't found in Kav's local timetable. Check the stop code."
        val stopRef = stop.optString("stop")
        val lat = stop.optDouble("lat", 0.0)
        val lon = stop.optDouble("lon", 0.0)
        if (stopRef.isBlank() || lat == 0.0 || lon == 0.0) return "Kav found the stop, but it has no usable location or reference."

        val now = System.currentTimeMillis() / 1000L
        val boardRaw = kav.departures(JSONObject().put("stop", stopRef).put("limit", 40).toString())
            ?: return "No departure board is available for this stop right now."
        val board = JSONArray(boardRaw)
        var next: JSONObject? = null
        for (i in 0 until board.length()) {
            val dep = board.optJSONObject(i) ?: continue
            if (dep.optString("line") != line) continue
            val at = dep.optLong("at", 0L)
            if (at >= now - 120 && at <= now + 45 * 60) {
                if (next == null || at < next!!.optLong("at", Long.MAX_VALUE)) next = dep
            }
        }
        val dep = next ?: return "No departure for line $line is scheduled at ${stop.optString("name", "this stop")} in the next 45 minutes."
        val scheduled = dep.optLong("at", 0L)
        val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(scheduled * 1000L))
        val title = "Line $line at ${stop.optString("name", "stop $stopCode")}: $time"
        if (dep.optBoolean("cancelled", false)) {
            return "✕ CANCELLED IN KAV'S TIMETABLE\n$title\nKav's departure board marks this departure as cancelled. Check the operator's latest notice before travelling."
        }

        val vehiclesRaw = kav.vehicles(JSONObject()
            .put("line", line)
            .put("near", JSONArray().put(lat).put(lon))
            .put("km", radiusKm)
            .toString())
        val vehicles = if (vehiclesRaw == null) null else JSONArray(vehiclesRaw)
        var disappeared = 0
        val nearbyCount = if (vehicles == null) -1 else {
            var count = 0
            val currentKeys = HashSet<String>()
            for (i in 0 until vehicles.length()) {
                val v = vehicles.optJSONObject(i) ?: continue
                if (v.optDouble("metres", Double.MAX_VALUE) <= radiusMetres) count++
                val key = v.optString("key").ifBlank { v.optString("plate") }
                if (key.isNotBlank()) currentKeys.add(key)
            }
            val previousKeys = prefs.getStringSet("last_vehicle_keys_$line", emptySet()) ?: emptySet()
            disappeared = previousKeys.count { !currentKeys.contains(it) }
            prefs.edit().putStringSet("last_vehicle_keys_$line", HashSet(currentKeys)).apply()
            count
        }
        val vanishedNote = if (warnDisappeared && disappeared > 0) "\n$disappeared vehicle(s) seen on the previous scan no longer appear in the live feed. This can also happen normally when a bus finishes its run or leaves the feed." else ""
        val live = if (dep.isNull("live")) null else dep.optLong("live", 0L).takeIf { it > 0 }
        val liveTime = live?.let { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it * 1000L)) }
        val shownTitle = if (liveTime == null) title else "$title · live $liveTime"
        if (live != null && live - scheduled >= delayThreshold * 60) {
            return when {
                nearbyCount == 0 -> "⚠ POSSIBLE GHOST / MAJOR DELAY\n$shownTitle\nLive estimate is at least $delayThreshold minutes later than schedule, and no vehicle is reporting within $radiusKm km. Check the operator's board before relying on it.$vanishedNote"
                nearbyCount > 0 -> "⚠ MAJOR LIVE DELAY\n$shownTitle\nLive estimate is at least $delayThreshold minutes later than schedule. $nearbyCount vehicle(s) reported within $radiusKm km.$vanishedNote"
                else -> "⚠ MAJOR LIVE DELAY\n$shownTitle\nLive estimate is at least $delayThreshold minutes later than schedule, but the vehicle feed is unavailable.$vanishedNote"
            }
        }
        if (nearbyCount == 0) {
            return "? UNCONFIRMED\n$shownTitle\nNo vehicle is reporting within $radiusKm km. This alone does not prove the bus is missing.$vanishedNote"
        }
        if (nearbyCount > 0) return "✓ LIVE VEHICLE SEEN\n$shownTitle\n$nearbyCount vehicle(s) for line $line reported within $radiusKm km.$vanishedNote"
        return "? LIVE FEED UNAVAILABLE\n$shownTitle\nKav couldn't reach the live vehicle feed, so this departure can't be verified.$vanishedNote"
    }
}
