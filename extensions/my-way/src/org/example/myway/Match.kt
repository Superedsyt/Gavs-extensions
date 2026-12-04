package org.example.myway

import org.json.JSONObject

/** Reading a route the way route rules get it (hooks.md) and testing it against a rule. */
object Match {
    const val NO_LINE = 1
    const val NO_CHANGE = 2

    class Ends(val fromLat: Double, val fromLon: Double, val toLat: Double, val toLon: Double)

    /** Where the route starts and ends: the first leg's start and the last leg's end. Null when a place is unknown. */
    fun ends(route: JSONObject): Ends? {
        val legs = route.optJSONArray("legs") ?: return null
        if (legs.length() == 0) return null
        val a = legs.optJSONObject(0)?.optJSONObject("from") ?: return null
        val b = legs.optJSONObject(legs.length() - 1)?.optJSONObject("to") ?: return null
        val fa = a.optDouble("lat", 0.0)
        val fo = a.optDouble("lon", 0.0)
        val ta = b.optDouble("lat", 0.0)
        val to = b.optDouble("lon", 0.0)
        if ((fa == 0.0 && fo == 0.0) || (ta == 0.0 && to == 0.0)) return null
        return Ends(fa, fo, ta, to)
    }

    private fun near(p: Place?, lat: Double, lon: Double, radius: Double) =
        p == null || metres(p.lat, p.lon, lat, lon) <= radius

    /** Is this trip one the rule is about: its start and end near the rule's (either way round, when [Rule.bothWays])? */
    fun scoped(rule: Rule, e: Ends, radius: Double): Boolean {
        val forward = near(rule.from, e.fromLat, e.fromLon, radius) && near(rule.to, e.toLat, e.toLon, radius)
        if (forward) return true
        return rule.bothWays && near(rule.from, e.toLat, e.toLon, radius) && near(rule.to, e.fromLat, e.fromLon, radius)
    }

    fun rides(route: JSONObject): List<JSONObject> {
        val legs = route.optJSONArray("legs") ?: return emptyList()
        val out = ArrayList<JSONObject>()
        for (i in 0 until legs.length()) {
            val leg = legs.optJSONObject(i) ?: continue
            if (leg.optString("kind") == "ride") out.add(leg)
        }
        return out
    }

    private fun leg(point: JSONObject?, key: String): JSONObject? = point?.optJSONObject(key)

    /** What the route lacks for the rule: 0 for nothing, else [NO_LINE] and/or [NO_CHANGE] added together. */
    fun check(rule: Rule, route: JSONObject, changeRadius: Double): Int {
        val rides = rides(route)
        var missing = 0

        val wanted = rule.lineList()
        if (wanted.isNotEmpty()) {
            val used = rides.any { r -> wanted.any { it.equals(r.str("lineNumber").trim(), ignoreCase = true) } }
            if (!used) missing = missing or NO_LINE
        }

        val at = rule.changeAt
        if (at != null) {
            var changed = false
            for (i in 0 until rides.size - 1) {
                val off = leg(rides[i], "to")
                val on = leg(rides[i + 1], "from")
                val offNear = off != null && metres(at.lat, at.lon, off.optDouble("lat", 0.0), off.optDouble("lon", 0.0)) <= changeRadius
                val onNear = on != null && metres(at.lat, at.lon, on.optDouble("lat", 0.0), on.optDouble("lon", 0.0)) <= changeRadius
                if (offNear || onNear) {
                    changed = true
                    break
                }
            }
            if (!changed && !(rule.allowDirect && rides.size <= 1)) missing = missing or NO_CHANGE
        }
        return missing
    }

    /** One text for a route, to tell two routes apart: its rides' lines, trips and times. */
    fun signature(route: JSONObject): String =
        rides(route).joinToString("|") { "${it.str("lineNumber")}@${it.optLong("dep")}#${it.str("trip")}" }
}
