package org.example.myway

import org.json.JSONObject

/** English or Hebrew, by Kav's own language. */
class L(private val hebrew: Boolean) {
    fun t(en: String, he: String): String = if (hebrew) he else en
}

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
