package org.example.commutecoach

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** One trip the rider searched. [at] is seconds since 1970; the origin is missing for "from where I was". */
class Trip(
    val at: Long,
    val hasFrom: Boolean,
    val fromName: String,
    val fromLat: Double,
    val fromLon: Double,
    val toName: String,
    val toLat: Double,
    val toLon: Double,
) {
    val key: String get() = "$at|${(toLat * 10000).toLong()}|${(toLon * 10000).toLong()}"
}

/**
 * Kav's Recent trips list is short, so every trip that kav.trips() shows is copied here, on the phone, and kept
 * (the newest 600). That is what lets a routine show up after a few weeks.
 */
class History(context: Context) {
    private val prefs = context.getSharedPreferences("commute_history", Context.MODE_PRIVATE)

    private fun read(): JSONArray = try {
        JSONArray(prefs.getString("trips", null) ?: "[]")
    } catch (e: Exception) {
        JSONArray()
    }

    @Synchronized
    fun all(): List<Trip> {
        val arr = read()
        val out = ArrayList<Trip>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(
                Trip(
                    at = o.optLong("at"),
                    hasFrom = o.optBoolean("hf"),
                    fromName = o.optString("fn"),
                    fromLat = o.optDouble("fla", 0.0),
                    fromLon = o.optDouble("flo", 0.0),
                    toName = o.optString("tn"),
                    toLat = o.optDouble("tla", 0.0),
                    toLon = o.optDouble("tlo", 0.0),
                )
            )
        }
        return out
    }

    /** Adds what kav.trips() gave. Answers how many trips were new, or -1 when the rider hasn't allowed it (null). */
    @Synchronized
    fun merge(json: String?): Int {
        if (json == null || json == "null") return -1
        val incoming = try {
            JSONArray(json)
        } catch (e: Exception) {
            return -1
        }
        val have = HashSet<String>()
        val kept = ArrayList<JSONObject>()
        val cur = read()
        for (i in 0 until cur.length()) {
            val o = cur.optJSONObject(i) ?: continue
            kept.add(o)
            have.add("${o.optLong("at")}|${(o.optDouble("tla") * 10000).toLong()}|${(o.optDouble("tlo") * 10000).toLong()}")
        }
        var added = 0
        for (i in 0 until incoming.length()) {
            val o = incoming.optJSONObject(i) ?: continue
            val to = o.optJSONObject("to") ?: continue
            if (to.isNull("lat") || to.isNull("lon")) continue
            val stops = o.optJSONArray("stopovers")
            if (stops != null && stops.length() > 0) continue
            val at = o.optLong("at")
            if (at <= 0) continue
            val from = o.optJSONObject("from")
            val e = JSONObject()
                .put("at", at)
                .put("hf", from != null)
                .put("fn", from?.str("name") ?: "")
                .put("fla", from?.optDouble("lat", 0.0) ?: 0.0)
                .put("flo", from?.optDouble("lon", 0.0) ?: 0.0)
                .put("tn", to.str("name"))
                .put("tla", to.optDouble("lat"))
                .put("tlo", to.optDouble("lon"))
            val key = "$at|${(to.optDouble("lat") * 10000).toLong()}|${(to.optDouble("lon") * 10000).toLong()}"
            if (have.add(key)) {
                kept.add(e)
                added++
            }
        }
        if (added > 0) {
            kept.sortByDescending { it.optLong("at") }
            val out = JSONArray()
            for (o in kept.take(600)) out.put(o)
            prefs.edit().putString("trips", out.toString()).apply()
        }
        return added
    }

    @Synchronized
    fun clear() {
        prefs.edit().remove("trips").apply()
    }
}
