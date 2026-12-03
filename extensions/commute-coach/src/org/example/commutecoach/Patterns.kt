package org.example.commutecoach

import java.util.Calendar

/** Trips to the same place (within 300 m), newest first. */
class Cluster(val lat: Double, val lon: Double, var name: String) {
    val trips = ArrayList<Trip>()
}

fun clusters(trips: List<Trip>): List<Cluster> {
    val out = ArrayList<Cluster>()
    for (t in trips.sortedByDescending { it.at }) {
        val c = out.firstOrNull { metres(it.lat, it.lon, t.toLat, t.toLon) <= 300 }
            ?: Cluster(t.toLat, t.toLon, t.toName).also { out.add(it) }
        c.trips.add(t)
    }
    return out
}

/** Israel's week: Sunday to Thursday (0), Friday (1), Saturday (2). */
fun bucketOf(cal: Calendar): Int = when (cal.get(Calendar.DAY_OF_WEEK)) {
    Calendar.FRIDAY -> 1
    Calendar.SATURDAY -> 2
    else -> 0
}

private fun minuteOfDay(cal: Calendar) = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

private fun circular(a: Int, b: Int): Int {
    val d = Math.abs(a - b)
    return Math.min(d, 1440 - d)
}

/**
 * How well a place fits "now": every earlier trip there counts, more when it is recent (45-day half-life-ish decay),
 * on the same kind of day, and near this time of day.
 */
fun score(c: Cluster, nowMs: Long, windowMin: Int): Double {
    val now = Calendar.getInstance().apply { timeInMillis = nowMs }
    val nowBucket = bucketOf(now)
    val nowMin = minuteOfDay(now)
    var sum = 0.0
    for (t in c.trips) {
        val whenMs = t.at * 1000
        if (whenMs > nowMs) continue
        val cal = Calendar.getInstance().apply { timeInMillis = whenMs }
        val ageDays = (nowMs - whenMs) / 86_400_000.0
        val decay = Math.exp(-ageDays / 45.0)
        val day = if (bucketOf(cal) == nowBucket) 1.0 else 0.15
        val diff = circular(minuteOfDay(cal), nowMin)
        val time = if (diff <= windowMin) 1.0 else if (diff <= 2 * windowMin) 0.4 else 0.0
        sum += decay * day * time
    }
    return sum
}

/** The start the rider most often used for trips to this place, when they gave one. */
fun commonOrigin(c: Cluster): Spot? {
    val groups = ArrayList<ArrayList<Trip>>()
    for (t in c.trips) {
        if (!t.hasFrom) continue
        val g = groups.firstOrNull { metres(it[0].fromLat, it[0].fromLon, t.fromLat, t.fromLon) <= 300 }
            ?: ArrayList<Trip>().also { groups.add(it) }
        g.add(t)
    }
    val best = groups.maxByOrNull { it.size } ?: return null
    return Spot(best[0].fromLat, best[0].fromLon, best[0].fromName)
}

class Typical(val bucket: Int, val minuteOfDay: Int, val count: Int)

/** The kind of day this place is most often visited on, and the middle of the times of day then. */
fun typical(c: Cluster): Typical? {
    val byBucket = Array(3) { ArrayList<Int>() }
    for (t in c.trips) {
        val cal = Calendar.getInstance().apply { timeInMillis = t.at * 1000 }
        byBucket[bucketOf(cal)].add(minuteOfDay(cal))
    }
    var bi = 0
    for (i in 1..2) if (byBucket[i].size > byBucket[bi].size) bi = i
    val list = byBucket[bi].sorted()
    if (list.isEmpty()) return null
    return Typical(bi, list[list.size / 2], list.size)
}
