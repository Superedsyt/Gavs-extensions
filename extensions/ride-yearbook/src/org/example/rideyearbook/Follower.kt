package org.example.rideyearbook

import org.json.JSONArray
import org.json.JSONObject

/**
 * Listens to the trip the rider follows (Kav tells it as it starts, moves from step to step, and ends) and, when it
 * ends, keeps the rides that were really taken: all of them when the rider arrived, the ones before the step the trip
 * was on when they ended it early.
 */
class Follower(private val store: Store) {
    private var trip: JSONObject? = null
    private var steps: JSONArray? = null
    private var stepIndex = -1

    @Synchronized
    fun onEvent(text: String) {
        val e = JSONObject(text)
        e.optJSONObject("trip")?.let { trip = it }
        e.optJSONArray("steps")?.let { steps = it }
        e.optJSONObject("step")?.let { stepIndex = it.optInt("index", stepIndex) }
        if (e.optString("event") != "end") return

        val arrived = e.optString("reason") == "arrived"
        val t = trip
        val rides = if (t != null) completedRides(t, arrived) else emptyList()
        var walk: Walk? = null
        if (arrived && t != null) {
            val dep = t.optLong("dep")
            walk = Walk("w|$dep", dep, walkMetres(t))
        }
        trip = null
        steps = null
        stepIndex = -1
        if (rides.isNotEmpty() || walk != null) store.add(rides, walk)
    }

    private fun walkMetres(t: JSONObject): Double {
        val legs = t.optJSONArray("legs") ?: return 0.0
        var sum = 0.0
        for (i in 0 until legs.length()) {
            val leg = legs.optJSONObject(i) ?: continue
            if (leg.optString("kind") == "walk") sum += leg.optDouble("metres", 0.0)
        }
        return sum
    }

    private fun completedRides(t: JSONObject, arrived: Boolean): List<Ride> {
        val s = steps ?: return emptyList()
        val legs = t.optJSONArray("legs") ?: return emptyList()
        val tripDep = t.optLong("dep")
        val out = ArrayList<Ride>()
        for (i in 0 until s.length()) {
            val step = s.optJSONObject(i) ?: continue
            if (step.optString("kind") != "ride") continue
            if (!arrived && i >= stepIndex) continue
            val li = step.optInt("legIndex", -1)
            if (li < 0 || li >= legs.length()) continue
            val leg = legs.optJSONObject(li) ?: continue
            val number = leg.str("lineNumber").trim()
            if (number.isEmpty()) continue
            val dep = if (leg.isNull("liveDep")) leg.optLong("dep") else leg.optLong("liveDep")
            val arr = if (leg.isNull("liveArr")) leg.optLong("arr") else leg.optLong("liveArr")
            if (dep <= 0 || arr <= dep || arr - dep > 8 * 3600) continue
            out.add(
                Ride(
                    key = "$tripDep|$li|$number|${leg.optLong("dep")}",
                    trip = tripDep.toString(),
                    number = number,
                    mode = leg.optInt("mode", 3),
                    fromName = leg.optJSONObject("from")?.str("name") ?: "",
                    toName = leg.optJSONObject("to")?.str("name") ?: "",
                    dep = dep,
                    arr = arr,
                    metres = rideMetres(leg),
                )
            )
        }
        return out
    }

    /** How far a ride went: along its road when Kav gives it, else along its stops, else in a straight line. */
    private fun rideMetres(leg: JSONObject): Double {
        val shape = leg.str("shape")
        if (shape.isNotEmpty()) {
            val pts = decodePolyline(shape)
            if (pts.size >= 2) return pathMetres(pts)
        }
        val list = leg.optJSONArray("stopList")
        if (list != null && list.length() >= 2) {
            val pts = ArrayList<DoubleArray>()
            for (i in 0 until list.length()) {
                val p = list.optJSONObject(i) ?: continue
                if (p.optDouble("lat", 0.0) != 0.0) pts.add(doubleArrayOf(p.optDouble("lat"), p.optDouble("lon")))
            }
            if (pts.size >= 2) return pathMetres(pts)
        }
        val a = leg.optJSONObject("from")
        val b = leg.optJSONObject("to")
        if (a != null && b != null && a.optDouble("lat", 0.0) != 0.0 && b.optDouble("lat", 0.0) != 0.0) {
            return metres(a.optDouble("lat"), a.optDouble("lon"), b.optDouble("lat"), b.optDouble("lon"))
        }
        return 0.0
    }
}
