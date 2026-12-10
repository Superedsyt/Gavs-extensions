package org.example.speakboard

import org.json.JSONArray
import org.json.JSONObject

/** What a stop's departures say when read aloud. */
object Board {
    /** A departure's time that counts: its live time when there is one. */
    private fun effective(d: JSONObject): Long = if (d.isNull("live")) d.optLong("at") else d.optLong("live")

    fun sentence(deps: JSONArray?, nowSec: Long, stopName: String, count: Int, sayStop: Boolean, platform: Boolean, l: L): String {
        val parts = ArrayList<String>()
        if (sayStop && stopName.isNotEmpty()) parts.add(stopName)
        val list = ArrayList<JSONObject>()
        if (deps != null) for (i in 0 until deps.length()) deps.optJSONObject(i)?.let { if (effective(it) >= nowSec - 60) list.add(it) }
        list.sortBy { effective(it) }
        if (list.isEmpty()) {
            parts.add(l.t("No departures soon.", "אין יציאות בקרוב."))
            return parts.joinToString(". ")
        }
        parts.add(if (list.size == 1) l.t("The next departure.", "היציאה הבאה.") else l.t("The next departures.", "היציאות הבאות."))
        for (d in list.take(count)) parts.add(one(d, nowSec, platform, l))
        return parts.joinToString(" ")
    }

    private fun one(d: JSONObject, nowSec: Long, platform: Boolean, l: L): String {
        val line = d.str("line")
        val to = d.str("to")
        val what = StringBuilder(l.t("Line $line", "קו $line"))
        if (to.isNotEmpty()) what.append(l.t(" to $to", " ל$to"))
        val plat = d.str("platform")
        if (platform && plat.isNotEmpty() && d.optInt("mode", 3) == 2) what.append(l.t(", platform $plat", ", רציף $plat"))
        val when_ = when {
            d.optBoolean("cancelled") -> l.t("cancelled", "בוטל")
            else -> {
                val mins = Math.floorDiv(effective(d) - nowSec + 30, 60L).toInt()
                when {
                    mins <= 0 -> l.t("now", "עכשיו")
                    mins == 1 -> l.t("in 1 minute", "בעוד דקה")
                    else -> l.t("in $mins minutes", "בעוד $mins דקות")
                }
            }
        }
        return "$what, $when_."
    }
}
