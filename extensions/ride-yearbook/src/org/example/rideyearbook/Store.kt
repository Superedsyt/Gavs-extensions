package org.example.rideyearbook

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** One ride taken. [dep] and [arr] are seconds since 1970 (when it was boarded and left); [trip] is the trip it was part of. */
class Ride(
    val key: String,
    val trip: String,
    val number: String,
    val mode: Int,
    val fromName: String,
    val toName: String,
    val dep: Long,
    val arr: Long,
    val metres: Double,
)

/** The walking of one trip that was finished, in meters. */
class Walk(val key: String, val at: Long, val metres: Double)

/** The rides, on the phone only: the newest 6000 rides and 3000 walks. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("ride_yearbook", Context.MODE_PRIVATE)

    private fun array(name: String): JSONArray = try {
        JSONArray(prefs.getString(name, null) ?: "[]")
    } catch (e: Exception) {
        JSONArray()
    }

    @Synchronized
    fun rides(): List<Ride> {
        val a = array("rides")
        val out = ArrayList<Ride>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            out.add(
                Ride(
                    key = o.optString("k"), trip = o.optString("t"), number = o.optString("n"), mode = o.optInt("m", 3),
                    fromName = o.optString("fn"), toName = o.optString("tn"),
                    dep = o.optLong("d"), arr = o.optLong("a"), metres = o.optDouble("mt", 0.0),
                )
            )
        }
        return out
    }

    @Synchronized
    fun walks(): List<Walk> {
        val a = array("walks")
        val out = ArrayList<Walk>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            out.add(Walk(o.optString("k"), o.optLong("at"), o.optDouble("mt", 0.0)))
        }
        return out
    }

    /** Adds rides (and a finished trip's walking). Answers how many rides were new: the same ride is never counted twice. */
    @Synchronized
    fun add(rides: List<Ride>, walk: Walk?): Int {
        val ra = array("rides")
        val seen = HashSet<String>()
        val kept = ArrayList<JSONObject>()
        for (i in 0 until ra.length()) {
            val o = ra.optJSONObject(i) ?: continue
            kept.add(o)
            seen.add(o.optString("k"))
        }
        var added = 0
        for (r in rides) {
            if (!seen.add(r.key)) continue
            kept.add(
                JSONObject().put("k", r.key).put("t", r.trip).put("n", r.number).put("m", r.mode)
                    .put("fn", r.fromName).put("tn", r.toName).put("d", r.dep).put("a", r.arr).put("mt", r.metres)
            )
            added++
        }
        if (added > 0) {
            kept.sortByDescending { it.optLong("d") }
            val out = JSONArray()
            for (o in kept.take(6000)) out.put(o)
            prefs.edit().putString("rides", out.toString()).apply()
        }
        if (walk != null) {
            val wa = array("walks")
            var have = false
            val ws = ArrayList<JSONObject>()
            for (i in 0 until wa.length()) {
                val o = wa.optJSONObject(i) ?: continue
                if (o.optString("k") == walk.key) have = true
                ws.add(o)
            }
            if (!have) {
                ws.add(JSONObject().put("k", walk.key).put("at", walk.at).put("mt", walk.metres))
                ws.sortByDescending { it.optLong("at") }
                val out = JSONArray()
                for (o in ws.take(3000)) out.put(o)
                prefs.edit().putString("walks", out.toString()).apply()
            }
        }
        return added
    }

    @Synchronized
    fun clear() {
        prefs.edit().remove("rides").remove("walks").apply()
    }
}
