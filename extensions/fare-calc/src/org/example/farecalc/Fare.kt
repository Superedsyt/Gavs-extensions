package org.example.farecalc

import kav.kavapp.api.Kav
import org.json.JSONObject
import java.util.Locale

fun JSONObject.str(key: String): String = if (isNull(key)) "" else optString(key)

fun metres(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
    val r = 6371000.0
    val p1 = Math.toRadians(aLat)
    val p2 = Math.toRadians(bLat)
    val dp = p2 - p1
    val dl = Math.toRadians(bLon - aLon)
    val h = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2)
    return 2 * r * Math.asin(Math.sqrt(h))
}

/** English or Hebrew, by Kav's own language. */
class L(private val hebrew: Boolean) {
    fun t(en: String, he: String): String = if (hebrew) he else en
}

/** The rider's settings. Prices are in shekels, as the settings hold them. */
class Prices(
    val discount: Double,
    val usePlanner: Boolean,
    val local: Double,
    val regional: Double,
    val long: Double,
    val localKm: Double,
    val longKm: Double,
    val transferMin: Int,
) {
    companion object {
        fun read(kav: Kav): Prices {
            val s = try {
                JSONObject(kav.settings())
            } catch (e: Exception) {
                JSONObject()
            }
            val localKm = s.optInt("local_km", 15).toDouble()
            return Prices(
                discount = s.optInt("discount", 0).coerceIn(0, 100).toDouble(),
                usePlanner = s.optBoolean("use_planner_fare", true),
                local = s.optDouble("local_price", 5.5),
                regional = s.optDouble("regional_price", 12.0),
                long = s.optDouble("long_price", 24.0),
                localKm = localKm,
                longKm = Math.max(s.optInt("long_km", 40).toDouble(), localKm),
                transferMin = Math.max(s.optInt("transfer_minutes", 90), 1),
            )
        }
    }
}

/**
 * One route's fare. [known]: the cost is the fare Kav's planner gave; otherwise it is estimated from the rider's prices.
 * [band]: 0 local, 1 regional, 2 long distance.
 */
class Est(
    val cost: Double,
    val known: Boolean,
    val band: Int,
    val dep: Long,
    val arr: Long,
    val lines: String,
    val train: Boolean,
    val sig: String,
)

object FareMath {
    private fun rides(route: JSONObject): List<JSONObject> {
        val legs = route.optJSONArray("legs") ?: return emptyList()
        val out = ArrayList<JSONObject>()
        for (i in 0 until legs.length()) {
            val leg = legs.optJSONObject(i) ?: continue
            if (leg.optString("kind") == "ride") out.add(leg)
        }
        return out
    }

    /** One text to tell routes apart, the same for a route in a search's tags and in a result's card. */
    fun signature(route: JSONObject): String {
        val r = rides(route)
        return "${route.optLong("dep")}|${route.optLong("arr")}|" +
            r.joinToString("|") { "${it.str("lineNumber")}@${it.optLong("dep")}#${it.str("trip")}" }
    }

    private fun bandOfCost(cost: Double, p: Prices): Int = when {
        cost <= (p.local + p.regional) / 2 -> 0
        cost <= (p.regional + p.long) / 2 -> 1
        else -> 2
    }

    /** Null for a route with no ride (a walk only). */
    fun estimate(route: JSONObject, p: Prices): Est? {
        val rides = rides(route)
        if (rides.isEmpty()) return null
        val first = rides.first()
        val last = rides.last()

        val a = first.optJSONObject("from")
        val b = last.optJSONObject("to")
        val km = if (a != null && b != null && a.optDouble("lat", 0.0) != 0.0 && b.optDouble("lat", 0.0) != 0.0) {
            metres(a.optDouble("lat"), a.optDouble("lon"), b.optDouble("lat"), b.optDouble("lon")) / 1000.0
        } else {
            0.0
        }

        val fare = if (route.has("fare") && !route.isNull("fare")) route.optDouble("fare", -1.0) else -1.0
        val known = p.usePlanner && route.str("provider").isEmpty() && fare >= 0
        var cost: Double
        val band: Int
        if (known) {
            cost = fare / 100.0 // Kav's own server gives agorot
            band = bandOfCost(cost, p)
        } else {
            band = if (km <= p.localKm) 0 else if (km <= p.longKm) 1 else 2
            cost = when (band) {
                0 -> {
                    val span = (last.optLong("arr") - first.optLong("dep")) / 60.0
                    p.local * Math.max(1, Math.ceil(span / p.transferMin).toInt())
                }
                1 -> p.regional
                else -> p.long
            }
        }
        cost *= (1 - p.discount / 100.0)

        val numbers = rides.map { it.str("lineNumber") }.filter { it.isNotEmpty() }
        return Est(
            cost = cost,
            known = known,
            band = band,
            dep = route.optLong("dep"),
            arr = route.optLong("arr"),
            lines = numbers.joinToString(" › "),
            train = rides.any { it.optInt("mode", 3) == 2 },
            sig = signature(route),
        )
    }

    fun money(e: Est, l: L): String {
        if (e.cost <= 0.004) return l.t("Free", "חינם")
        return (if (e.known) "" else "~") + "₪" + String.format(Locale.US, "%.2f", e.cost)
    }

    fun bandName(band: Int, l: L): String = when (band) {
        0 -> l.t("Local", "עירוני")
        1 -> l.t("Regional", "אזורי")
        else -> l.t("Long distance", "בין־עירוני")
    }
}
