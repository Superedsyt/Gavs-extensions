package org.example.tripcal

import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date

/** A route read into what a person says about it. */
class Step(val kind: String, val line: String, val from: String, val to: String, val dep: Long, val arr: Long, val metres: Int)

class Summary(val from: String, val to: String, val dep: Long, val arr: Long, val steps: List<Step>) {
    val lines: String get() = steps.filter { it.kind == "ride" }.map { it.line }.filter { it.isNotEmpty() }.distinct().joinToString(" + ")
    val firstRide: Step? get() = steps.firstOrNull { it.kind == "ride" }

    companion object {
        fun of(route: JSONObject): Summary? {
            val legs = route.optJSONArray("legs") ?: return null
            if (legs.length() == 0) return null
            val steps = ArrayList<Step>()
            for (i in 0 until legs.length()) {
                val leg = legs.optJSONObject(i) ?: continue
                val kind = leg.optString("kind")
                if (kind != "ride" && kind != "walk") continue
                val live = kind == "ride"
                steps.add(
                    Step(
                        kind, leg.str("lineNumber"),
                        leg.optJSONObject("from")?.str("name") ?: "", leg.optJSONObject("to")?.str("name") ?: "",
                        if (live && !leg.isNull("liveDep")) leg.optLong("liveDep") else leg.optLong("dep"),
                        if (live && !leg.isNull("liveArr")) leg.optLong("liveArr") else leg.optLong("arr"),
                        leg.optInt("metres", 0),
                    )
                )
            }
            val first = legs.optJSONObject(0)?.optJSONObject("from")
            val last = legs.optJSONObject(legs.length() - 1)?.optJSONObject("to")
            return Summary(first?.str("name") ?: "", last?.str("name") ?: "", route.optLong("dep"), route.optLong("arr"), steps)
        }
    }
}

object Words {
    private fun clock(sec: Long, twelve: Boolean, l: L): String =
        SimpleDateFormat(if (twelve) "h:mm a" else "HH:mm", l.locale).format(Date(sec * 1000))

    fun title(s: Summary, l: L): String {
        val to = s.to.ifEmpty { l.t("my destination", "היעד") }
        return if (s.lines.isNotEmpty()) l.t("${s.lines} to $to", "${s.lines} ל$to") else l.t("Trip to $to", "נסיעה אל $to")
    }

    /** The steps, one per line (or a single line when [full] is false). */
    fun text(s: Summary, l: L, full: Boolean, twelve: Boolean): String {
        val to = s.to.ifEmpty { l.t("my destination", "היעד") }
        val head = l.t(
            "Trip to $to: leave ${clock(s.dep, twelve, l)}, arrive ${clock(s.arr, twelve, l)}",
            "נסיעה אל $to: יציאה ${clock(s.dep, twelve, l)}, הגעה ${clock(s.arr, twelve, l)}",
        )
        val ride = s.firstRide
        if (!full) {
            return if (ride != null) {
                head + l.t(". ${ride.line.ifEmpty { "Ride" }} from ${ride.from} at ${clock(ride.dep, twelve, l)}.", ". ${ride.line.ifEmpty { "נסיעה" }} מ${ride.from} ב-${clock(ride.dep, twelve, l)}.")
            } else head + "."
        }
        val out = StringBuilder(head).append("\n")
        for (st in s.steps) {
            if (st.kind == "ride") {
                out.append(l.t("${clock(st.dep, twelve, l)}  Line ${st.line}: ${st.from} ${l.arrow} ${st.to} (${clock(st.arr, twelve, l)})",
                    "${clock(st.dep, twelve, l)}  קו ${st.line}: ${st.from} ${l.arrow} ${st.to} (${clock(st.arr, twelve, l)})")).append("\n")
            } else {
                val min = Math.max(1L, (st.arr - st.dep) / 60)
                out.append(l.t("${clock(st.dep, twelve, l)}  Walk $min min${if (st.to.isNotEmpty()) " to ${st.to}" else ""}",
                    "${clock(st.dep, twelve, l)}  הליכה $min דק׳${if (st.to.isNotEmpty()) " אל ${st.to}" else ""}")).append("\n")
            }
        }
        return out.toString().trimEnd()
    }
}
