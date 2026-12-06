package org.example.rideyearbook

import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale

/** English or Hebrew, by Kav's own language. */
class L(private val hebrew: Boolean) {
    val locale: Locale = if (hebrew) Locale("he") else Locale.ENGLISH
    fun t(en: String, he: String): String = if (hebrew) he else en
    fun count(n: Int): String = NumberFormat.getIntegerInstance(locale).format(n)
    fun km(metres: Double): String {
        val km = metres / 1000.0
        return if (km < 100) String.format(locale, "%.1f", km) else NumberFormat.getIntegerInstance(locale).format(Math.round(km))
    }
    fun hours(seconds: Long): String {
        val h = seconds / 3600.0
        return if (h < 10) String.format(locale, "%.1f", h) else NumberFormat.getIntegerInstance(locale).format(Math.round(h))
    }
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

/** A Google encoded polyline at five decimals, as points [lat, lon]. A damaged one gives what could be read. */
fun decodePolyline(s: String): List<DoubleArray> {
    val out = ArrayList<DoubleArray>()
    var i = 0
    var lat = 0
    var lon = 0
    try {
        while (i < s.length) {
            var shift = 0
            var result = 0
            var b: Int
            do {
                b = s[i++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            lat += if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
            shift = 0
            result = 0
            do {
                b = s[i++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            lon += if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
            out.add(doubleArrayOf(lat / 1e5, lon / 1e5))
        }
    } catch (e: IndexOutOfBoundsException) {
    }
    return out
}

fun pathMetres(points: List<DoubleArray>): Double {
    var sum = 0.0
    for (i in 1 until points.size) sum += metres(points[i - 1][0], points[i - 1][1], points[i][0], points[i][1])
    return sum
}
