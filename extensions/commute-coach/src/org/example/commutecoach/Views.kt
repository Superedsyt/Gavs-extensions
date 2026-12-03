package org.example.commutecoach

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import kav.kavapp.api.Kav
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Views(private val kav: Kav, private val coach: Coach, private val l: L) {

    private fun clock(sec: Long): String {
        val twelve = try {
            JSONObject(kav.prefs()).optInt("clock", 24) == 12
        } catch (e: Exception) {
            false
        }
        return SimpleDateFormat(if (twelve) "h:mm a" else "HH:mm", Locale.getDefault()).format(Date(sec * 1000))
    }

    private fun block(type: String) = JSONObject().put("type", type)

    private fun planAction(name: String, lat: Double, lon: Double) =
        JSONObject().put("plan", JSONObject().put("lat", lat).put("lon", lon).put("name", name))

    private fun bucketName(b: Int) = when (b) {
        1 -> l.t("Fridays", "בימי שישי")
        2 -> l.t("Saturdays", "בשבתות")
        else -> l.t("Sun to Thu", "בימים א׳ עד ה׳")
    }

    // ---- Reading a planned route -------------------------------------------------------------------------------

    private class Ride(val line: String, val from: String, val to: String, val board: Long, val lateMin: Int)

    private fun firstRide(route: JSONObject): Ride? {
        val legs = route.optJSONArray("legs") ?: return null
        for (i in 0 until legs.length()) {
            val leg = legs.optJSONObject(i) ?: continue
            if (leg.optString("kind") != "ride") continue
            val dep = leg.optLong("dep")
            val live = if (leg.isNull("liveDep")) null else leg.optLong("liveDep")
            return Ride(
                line = leg.str("lineNumber"),
                from = leg.optJSONObject("from")?.str("name") ?: "",
                to = leg.optJSONObject("to")?.str("name") ?: "",
                board = live ?: dep,
                lateMin = if (live != null) ((live - dep) / 60).toInt() else 0,
            )
        }
        return null
    }

    private fun lateText(min: Int): String? = when {
        min >= 1 -> l.t("running $min min late", "מאחר ב-$min דק׳")
        min <= -1 -> l.t("${-min} min early", "מקדים ב-${-min} דק׳")
        else -> null
    }

    private fun summary(r: Result): String {
        val route = r.route ?: return ""
        val leave = clock(route.optLong("dep"))
        val ride = firstRide(route)
            ?: return l.t("Leave by $leave · walk", "לצאת עד $leave · הליכה")
        val parts = ArrayList<String>()
        parts.add(l.t("Leave by $leave", "לצאת עד $leave"))
        val line = if (ride.line.isNotEmpty()) l.t("line ${ride.line}", "קו ${ride.line}") else l.t("your ride", "הנסיעה")
        parts.add(l.t("$line at ${clock(ride.board)}", "$line ב-${clock(ride.board)}"))
        lateText(ride.lateMin)?.let { parts.add(it) }
        return parts.joinToString(" · ")
    }

    // ---- The Home card -----------------------------------------------------------------------------------------

    fun homeCard(context: Context): View {
        val ui = kav.ui()
        val box = FrameLayout(context)
        val cached = coach.fresh()
        if (cached != null) {
            box.addView(render(context, cached))
        } else {
            box.addView(ui.row(context, "clock", l.t("Commute Coach", "מאמן נסיעות"), l.t("Checking your usual trip…", "בודק את הנסיעה הקבועה שלך…"), null))
            coach.refresh { result ->
                coach.onMain {
                    box.removeAllViews()
                    box.addView(render(context, result))
                }
            }
        }
        return ui.card(context, box)
    }

    private fun render(context: Context, r: Result): View {
        val ui = kav.ui()
        val title = l.t("Commute Coach", "מאמן נסיעות")
        val c = r.cluster
        val to = if (c != null) l.t("To ${c.name}", "ל${c.name}") else title
        return when (r.state) {
            State.NOT_ALLOWED -> ui.row(
                context, "info", title,
                l.t("Allow \"Read your trip history\" to start", "אשרו \"קריאת היסטוריית הנסיעות\" כדי להתחיל"),
            ) { ui.sheet(context, title, ui.blocks(context, allowJson())) }

            State.LEARNING -> ui.row(
                context, "clock", title,
                l.t("Still learning: ${r.seen} trips seen. Plan a few trips and a routine will show up.",
                    "עדיין לומד: ${r.seen} נסיעות נראו. תכננו כמה נסיעות ושגרה תופיע."),
            ) { ui.sheet(context, l.t("Usual trips", "נסיעות קבועות"), usualView(context)) }

            State.NO_MATCH -> ui.row(
                context, "clock", title,
                l.t("No usual trip for this time of day", "אין נסיעה קבועה לשעה הזו"),
            ) { ui.sheet(context, l.t("Usual trips", "נסיעות קבועות"), usualView(context)) }

            State.NO_ORIGIN -> ui.row(
                context, "pin", to,
                l.t("Turn on location for Kav so I can check live times", "הפעילו מיקום עבור Kav כדי שאבדוק זמנים בזמן אמת"),
            ) { ui.sheet(context, title, ui.blocks(context, originJson(r))) }

            State.ERROR -> ui.row(
                context, "warning", to,
                l.t("Can't reach the planner right now", "אי אפשר להגיע למתכנן כרגע"),
            ) { ui.sheet(context, title, ui.blocks(context, originJson(r))) }

            State.OK -> {
                val ride = r.route?.let { firstRide(it) }
                ui.row(context, if (ride != null && ride.line.isNotEmpty()) "bus" else "walk", to, summary(r)) {
                    ui.sheet(context, to, ui.blocks(context, detailJson(r)))
                }
            }
        }
    }

    // ---- Sheets and the page -----------------------------------------------------------------------------------

    private fun allowJson(): String {
        val blocks = JSONArray()
            .put(
                block("notice").put(
                    "text",
                    l.t(
                        "Commute Coach learns from the trips you plan in Kav. Open this extension's page in Settings and switch on \"Read your trip history\". It is off until you do, and your trips stay on this phone.",
                        "מאמן הנסיעות לומד מהנסיעות שאתם מתכננים ב-Kav. פתחו את דף ההרחבה בהגדרות והפעילו \"קריאת היסטוריית הנסיעות\". זה כבוי עד שתפעילו, והנסיעות נשארות בטלפון."
                    )
                )
            )
            .put(block("button").put("label", l.t("Open this extension's page", "פתיחת דף ההרחבה")).put("style", "primary").put("action", JSONObject().put("settings", true)))
        return JSONObject().put("title", l.t("Commute Coach", "מאמן נסיעות"))
            .put("sections", JSONArray().put(JSONObject().put("blocks", blocks))).toString()
    }

    private fun originJson(r: Result): String {
        val c = r.cluster
        val blocks = JSONArray()
        val msg = if (r.state == State.NO_ORIGIN) {
            l.t(
                "I know where you usually go at this time, but not where you are. Allow location for Kav in Android's settings (and keep \"Use my phone's last known location\" on here), then open Home again.",
                "אני יודע לאן אתם בדרך כלל נוסעים בשעה הזו, אבל לא איפה אתם. אשרו מיקום עבור Kav בהגדרות אנדרואיד (והשאירו את \"שימוש במיקום האחרון\" מופעל כאן) ופתחו שוב את הבית."
            )
        } else {
            l.t("Kav's planner didn't answer. Check your connection and open Home again.", "המתכנן של Kav לא ענה. בדקו את החיבור ופתחו שוב את הבית.")
        }
        blocks.put(block("notice").put("text", msg))
        if (c != null) {
            blocks.put(block("button").put("label", l.t("Plan a trip to ${c.name}", "תכנון נסיעה ל${c.name}")).put("style", "primary").put("action", planAction(c.name, c.lat, c.lon)))
        }
        return JSONObject().put("title", l.t("Commute Coach", "מאמן נסיעות"))
            .put("sections", JSONArray().put(JSONObject().put("blocks", blocks))).toString()
    }

    private fun detailJson(r: Result): String {
        val c = r.cluster!!
        val route = r.route!!
        val blocks = JSONArray()
        blocks.put(block("metric").put("label", l.t("Leave by", "לצאת עד")).put("value", clock(route.optLong("dep"))))
        blocks.put(block("metric").put("label", l.t("Arrive", "הגעה")).put("value", clock(route.optLong("arr"))))
        if (!r.fromGps && r.origin != null && r.origin.name.isNotEmpty()) {
            blocks.put(block("text").put("text", l.t("From ${r.origin.name}, where you usually start.", "מ${r.origin.name}, משם אתם בדרך כלל יוצאים.")).put("style", "caption"))
        }
        val legs = route.optJSONArray("legs")
        if (legs != null) {
            for (i in 0 until legs.length()) {
                val leg = legs.optJSONObject(i) ?: continue
                when (leg.optString("kind")) {
                    "walk" -> {
                        val min = Math.max(1L, (leg.optLong("arr") - leg.optLong("dep")) / 60)
                        val dest = leg.optJSONObject("to")?.str("name") ?: ""
                        val row = block("row").put("icon", "walk").put("title", l.t("Walk $min min", "הליכה $min דק׳"))
                        if (dest.isNotEmpty()) row.put("subtitle", l.t("to $dest", "אל $dest"))
                        blocks.put(row)
                    }
                    "ride" -> {
                        val ride = firstRideOf(leg)
                        val icon = if (leg.optInt("mode", 3) == 2 || leg.optInt("mode", 3) == 0) "train" else "bus"
                        val row = block("row").put("icon", icon)
                            .put("title", if (ride.line.isNotEmpty()) l.t("Line ${ride.line}", "קו ${ride.line}") else l.t("Ride", "נסיעה"))
                            .put("value", clock(ride.board))
                        val sub = listOfNotNull("${ride.from} → ${ride.to}".takeIf { ride.from.isNotEmpty() && ride.to.isNotEmpty() }, lateText(ride.lateMin))
                        if (sub.isNotEmpty()) row.put("subtitle", sub.joinToString(" · "))
                        blocks.put(row)
                    }
                }
            }
        }
        blocks.put(block("button").put("label", l.t("Open in the planner", "פתיחה במתכנן")).put("style", "primary").put("action", planAction(c.name, c.lat, c.lon)))
        return JSONObject().put("title", l.t("To ${c.name}", "ל${c.name}"))
            .put("sections", JSONArray().put(JSONObject().put("blocks", blocks))).toString()
    }

    private fun firstRideOf(leg: JSONObject): Ride {
        val dep = leg.optLong("dep")
        val live = if (leg.isNull("liveDep")) null else leg.optLong("liveDep")
        return Ride(
            leg.str("lineNumber"),
            leg.optJSONObject("from")?.str("name") ?: "",
            leg.optJSONObject("to")?.str("name") ?: "",
            live ?: dep,
            if (live != null) ((live - dep) / 60).toInt() else 0,
        )
    }

    /** Every place the history shows a routine for, with when it usually happens. */
    fun usualJson(): String {
        val trips = coach.history.all()
        val sections = JSONArray()
        val top = JSONArray()
        if (trips.isEmpty()) {
            top.put(
                block("notice").put(
                    "text",
                    l.t(
                        "Nothing learned yet. Switch on \"Read your trip history\" on this extension's page, then plan a few trips.",
                        "עדיין לא נלמד כלום. הפעילו \"קריאת היסטוריית הנסיעות\" בדף ההרחבה ותכננו כמה נסיעות."
                    )
                )
            )
        } else {
            top.put(block("metric").put("label", l.t("Trips remembered", "נסיעות שנזכרו")).put("value", trips.size.toString()))
        }
        sections.put(JSONObject().put("blocks", top))

        val rows = JSONArray()
        for (c in clusters(trips).filter { it.trips.size >= 2 }.sortedByDescending { it.trips.size }.take(30)) {
            val tp = typical(c) ?: continue
            val hh = tp.minuteOfDay / 60
            val mm = tp.minuteOfDay % 60
            val time = String.format(Locale.US, "%02d:%02d", hh, mm)
            rows.put(
                block("row").put("icon", "pin").put("title", c.name.ifEmpty { l.t("A place", "מקום") })
                    .put("subtitle", l.t("Usually around $time, ${bucketName(tp.bucket)}", "בדרך כלל בסביבות $time, ${bucketName(tp.bucket)}"))
                    .put("value", l.t("${c.trips.size} trips", "${c.trips.size} נסיעות"))
                    .put("action", planAction(c.name, c.lat, c.lon))
            )
        }
        if (rows.length() > 0) sections.put(JSONObject().put("title", l.t("Places you go to again", "מקומות שאתם חוזרים אליהם")).put("blocks", rows))
        return JSONObject().put("title", l.t("Usual trips", "נסיעות קבועות")).put("sections", sections).toString()
    }

    fun usualView(context: Context): View = kav.ui().blocks(context, usualJson())
}
