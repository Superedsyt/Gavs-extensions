package org.example.walkit

import kav.kavapp.api.Kav
import kav.kavapp.api.KavExtension
import org.json.JSONArray
import org.json.JSONObject

private fun JSONObject.str(key: String): String = if (isNull(key)) "" else optString(key)

private fun metres(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
    val r = 6371000.0
    val p1 = Math.toRadians(aLat)
    val p2 = Math.toRadians(bLat)
    val dp = p2 - p1
    val dl = Math.toRadians(bLon - aLon)
    val h = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2)
    return 2 * r * Math.asin(Math.sqrt(h))
}

class WalkIt : KavExtension {
    /** Streets bend: a walk is about a third longer than the straight line between its ends. */
    private val detour = 1.3

    override fun start(kav: Kav) {
        kav.provide("results.annotate") { input ->
            val root = JSONObject(input)
            val he = root.optJSONObject("query")?.optString("locale") == "he"
            fun t(en: String, hebrew: String) = if (he) hebrew else en
            val s = try { JSONObject(kav.settings()) } catch (e: Exception) { JSONObject() }
            val kmh = when (s.optString("pace", "usual")) { "slow" -> 4.0; "fast" -> 6.0; else -> 5.0 }
            val mps = kmh * 1000 / 3600
            val marginSec = s.optInt("margin", 3) * 60
            val hopM = s.optInt("hop", 500)

            fun walkSec(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double =
                if (aLat == 0.0 || bLat == 0.0) Double.MAX_VALUE else metres(aLat, aLon, bLat, bLon) * detour / mps

            val routes = root.getJSONArray("routes")
            val out = JSONArray()
            for (i in 0 until routes.length()) {
                val tags = JSONArray()
                try {
                    val legs = routes.getJSONObject(i).optJSONArray("legs")
                    if (legs != null && legs.length() > 0) {
                        val rides = (0 until legs.length()).map { legs.getJSONObject(it) }.filter { it.optString("kind") == "ride" }
                        if (rides.isNotEmpty()) {
                            val first = legs.getJSONObject(0).optJSONObject("from")
                            val last = legs.getJSONObject(legs.length() - 1).optJSONObject("to")
                            val route = routes.getJSONObject(i)
                            val total = route.optLong("arr") - route.optLong("dep")

                            // The whole way on foot, against the route's own time.
                            if (first != null && last != null) {
                                val w = walkSec(first.optDouble("lat", 0.0), first.optDouble("lon", 0.0), last.optDouble("lat", 0.0), last.optDouble("lon", 0.0))
                                if (w <= total + marginSec) tags.put("walk_all")
                            }
                            // One ride at a time: a short hop, or a walk shorter than the wait and the ride.
                            for (idx in 0 until legs.length()) {
                                val leg = legs.getJSONObject(idx)
                                if (leg.optString("kind") != "ride" || tags.length() >= 3) continue
                                val a = leg.optJSONObject("from") ?: continue
                                val b = leg.optJSONObject("to") ?: continue
                                val straight = metres(a.optDouble("lat", 0.0), a.optDouble("lon", 0.0), b.optDouble("lat", 0.0), b.optDouble("lon", 0.0))
                                if (a.optDouble("lat", 0.0) == 0.0 || b.optDouble("lat", 0.0) == 0.0) continue
                                val line = leg.str("lineNumber")
                                val walk = straight * detour / mps
                                val prev = if (idx > 0) legs.getJSONObject(idx - 1) else null
                                val wait = if (prev != null && prev.optString("kind") == "wait") prev.optLong("arr") - prev.optLong("dep") else 0L
                                val ride = leg.optLong("arr") - leg.optLong("dep")
                                val walkMin = Math.max(1, Math.round(walk / 60.0).toInt())
                                if (straight <= hopM) {
                                    tags.put(t("Line $line is only ${Math.round(straight / 10.0) * 10} m: walkable", "קו $line הוא רק ${Math.round(straight / 10.0) * 10} מ׳: אפשר ללכת"))
                                } else if (wait > 0 && walk < wait + ride) {
                                    tags.put(t("Line $line: a $walkMin min walk, you wait ${Math.round(wait / 60.0)}", "קו $line: הליכה של $walkMin דק׳, אתם מחכים ${Math.round(wait / 60.0)}"))
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    kav.log("route $i skipped: $e")
                }
                out.put(tags)
            }
            out.toString()
        }
        kav.log("Walk It? started")
    }
}
