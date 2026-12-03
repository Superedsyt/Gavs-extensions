package org.example.linelog

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** One ride taken. [at] is seconds since 1970; [key] makes sure a ride is only counted once. */
class Ride(
    val number: String,
    val mode: Int,
    val from: String,
    val to: String,
    val toLat: Double,
    val toLon: Double,
    val at: Long,
    val key: String,
)

/** One line in the log. [kind] is "bus", "train" or "rail". */
class Entry(
    val number: String,
    val kind: String,
    val rides: Int,
    val first: Long,
    val last: Long,
    val from: String,
    val to: String,
    val toLat: Double,
    val toLon: Double,
)

fun kindOf(mode: Int): String = when (mode) {
    2 -> "train"
    0, 1 -> "rail"
    else -> "bus"
}

/** The log, kept in the extension's own preferences on the phone. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("line_log", Context.MODE_PRIVATE)

    private fun read(): JSONObject = try {
        JSONObject(prefs.getString("db", null) ?: "{}")
    } catch (e: Exception) {
        JSONObject()
    }

    @Synchronized
    fun entries(): List<Entry> {
        val lines = read().optJSONObject("lines") ?: return emptyList()
        val out = ArrayList<Entry>()
        val keys = lines.keys()
        while (keys.hasNext()) {
            val e = lines.optJSONObject(keys.next()) ?: continue
            out.add(
                Entry(
                    number = e.optString("n"),
                    kind = e.optString("k", "bus"),
                    rides = e.optInt("c", 1),
                    first = e.optLong("f"),
                    last = e.optLong("l"),
                    from = e.optString("from"),
                    to = e.optString("to"),
                    toLat = e.optDouble("lat", 0.0),
                    toLon = e.optDouble("lon", 0.0),
                )
            )
        }
        return out
    }

    /** Adds rides; answers the numbers of lines that were not in the log before. */
    @Synchronized
    fun add(rides: List<Ride>): List<String> {
        val db = read()
        val lines = db.optJSONObject("lines") ?: JSONObject().also { db.put("lines", it) }
        val seen = db.optJSONArray("seen") ?: JSONArray().also { db.put("seen", it) }
        val seenSet = HashSet<String>()
        for (i in 0 until seen.length()) seenSet.add(seen.optString(i))

        val fresh = ArrayList<String>()
        for (r in rides) {
            if (!seenSet.add(r.key)) continue
            seen.put(r.key)
            val kind = kindOf(r.mode)
            val id = kind + "|" + r.number
            val e = lines.optJSONObject(id)
            if (e == null) {
                fresh.add(r.number)
                lines.put(id, JSONObject().put("n", r.number).put("k", kind).put("c", 1).put("f", r.at))
            }
            val cur = lines.getJSONObject(id)
            if (e != null) cur.put("c", cur.optInt("c", 1) + 1)
            cur.put("l", r.at).put("from", r.from).put("to", r.to).put("lat", r.toLat).put("lon", r.toLon)
        }

        if (seen.length() > 200) {
            val trimmed = JSONArray()
            for (i in seen.length() - 200 until seen.length()) trimmed.put(seen.get(i))
            db.put("seen", trimmed)
        }
        prefs.edit().putString("db", db.toString()).apply()
        return fresh
    }

    @Synchronized
    fun clear() {
        prefs.edit().remove("db").apply()
    }
}
