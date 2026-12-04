package org.example.myway

import kav.kavapp.api.Kav
import org.json.JSONArray
import org.json.JSONObject

/** The three hooks: hide routes that break a rule, mark the ones that keep one, and look for more that keep it. */
class RuleHooks(private val kav: Kav, private val rules: Rules, private val l: L) {

    private fun setting(key: String, default: Int): Double = try {
        JSONObject(kav.settings()).optInt(key, default).toDouble()
    } catch (e: Exception) {
        default.toDouble()
    }

    /** [scoped]: some rule is about this trip. [ok]: and the route keeps one of them. [reason]: why not, when it doesn't. */
    private class Judged(val scoped: Boolean, val ok: Boolean, val reason: String?)

    private fun judge(route: JSONObject, active: List<Rule>, radius: Double, changeRadius: Double): Judged {
        val e = Match.ends(route) ?: return Judged(false, true, null)
        var first: Rule? = null
        var firstMissing = 0
        for (rule in active) {
            if (!Match.scoped(rule, e, radius)) continue
            val missing = Match.check(rule, route, changeRadius)
            if (missing == 0) return Judged(true, true, null)
            if (first == null) {
                first = rule
                firstMissing = missing
            }
        }
        val rule = first ?: return Judged(false, true, null)
        val parts = ArrayList<String>()
        if (firstMissing and Match.NO_LINE != 0) {
            val lines = rule.lineList().joinToString(l.t(" or ", " או "))
            parts.add(l.t("not on line $lines", "לא בקו $lines"))
        }
        if (firstMissing and Match.NO_CHANGE != 0) {
            val stop = rule.changeAt?.name?.ifEmpty { null } ?: l.t("the chosen stop", "התחנה שנבחרה")
            parts.add(l.t("no change at $stop", "אין החלפה ב$stop"))
        }
        return Judged(true, false, "“${rule.title(l)}”: ${parts.joinToString(", ")}")
    }

    private fun active(): List<Rule> = rules.all.filter { it.enabled }

    /** results.filter: true keeps a route, a text drops it and is shown to the rider as the reason. */
    fun filter(input: String): String {
        val routes = JSONObject(input).getJSONArray("routes")
        val act = active()
        val radius = setting("radius", 700)
        val changeRadius = setting("change_radius", 250)
        val out = JSONArray()
        for (i in 0 until routes.length()) {
            val j = judge(routes.getJSONObject(i), act, radius, changeRadius)
            if (j.ok) out.put(true) else out.put(j.reason ?: false)
        }
        return out.toString()
    }

    /** results.annotate: a tag on each route that keeps one of the rules for its trip. */
    fun annotate(input: String): String {
        val routes = JSONObject(input).getJSONArray("routes")
        val act = active()
        val radius = setting("radius", 700)
        val changeRadius = setting("change_radius", 250)
        val out = JSONArray()
        for (i in 0 until routes.length()) {
            val j = judge(routes.getJSONObject(i), act, radius, changeRadius)
            out.put(if (j.scoped && j.ok) JSONArray().put("mine") else JSONArray())
        }
        return out.toString()
    }

    /**
     * results.add: Kav's planner shows a handful of routes, and the one the rider's rule wants may not be among them.
     * When fewer than three kept routes are on screen, ask Kav's planner again (other times, other settings) and add
     * routes that keep a rule, up to the three that are missing. Within the 20 seconds Kav gives it.
     */
    fun add(input: String): String {
        val o = JSONObject(input)
        val q = o.getJSONObject("query")
        if (q.optString("reason", "search") != "search") return "[]"
        val from = q.optJSONArray("from") ?: return "[]"
        val to = q.optJSONArray("to") ?: return "[]"
        val radius = setting("radius", 700)
        val changeRadius = setting("change_radius", 250)
        val act = active()
        val here = Match.Ends(from.optDouble(0), from.optDouble(1), to.optDouble(0), to.optDouble(1))
        if (act.none { Match.scoped(it, here, radius) }) return "[]"

        val seen = HashSet<String>()
        var kept = 0
        val existing = o.optJSONArray("routes") ?: JSONArray()
        for (i in 0 until existing.length()) {
            val r = existing.getJSONObject(i)
            seen.add(Match.signature(r))
            val j = judge(r, act, radius, changeRadius)
            if (j.scoped && j.ok) kept++
        }
        val need = 3 - kept
        if (need <= 0) return "[]"

        val way = q.optString("way", "d")
        val now = q.optLong("now", System.currentTimeMillis() / 1000)
        val base = if (q.optLong("at") > 0) q.optLong("at") else now
        val shifts = intArrayOf(0, 10, 20, 35, 50)
        val settingsTries = arrayOf<String?>(null, "fnnt", "nmnn")
        val deadline = System.currentTimeMillis() + 14_000
        val found = ArrayList<Pair<String, Long>>()

        outer@ for (minutes in shifts) {
            for (s in settingsTries) {
                if (found.size >= need || System.currentTimeMillis() > deadline) break@outer
                val at = if (way == "a") base - minutes * 60L else base + minutes * 60L
                val pq = JSONObject().put("from", from).put("to", to).put("at", at).put("way", way)
                if (s != null) pq.put("settings", s) else if (q.has("settings")) pq.put("settings", q.getString("settings"))
                if (q.has("modes")) pq.put("modes", q.get("modes"))
                val answer = try {
                    kav.plan(pq.toString())
                } catch (e: Exception) {
                    kav.log("plan failed: $e")
                    null
                } ?: continue
                val routes = JSONObject(answer).optJSONArray("routes") ?: continue
                for (i in 0 until routes.length()) {
                    val r = routes.getJSONObject(i)
                    val sig = Match.signature(r)
                    if (!seen.add(sig)) continue
                    val j = judge(r, act, radius, changeRadius)
                    if (j.scoped && j.ok && r.has("ref")) {
                        found.add(r.getString("ref") to r.optLong("dep"))
                        if (found.size >= need) break
                    }
                }
            }
        }
        val out = JSONArray()
        for ((ref, _) in found.sortedBy { it.second }.take(need)) out.put(JSONObject().put("ref", ref))
        kav.log("added ${out.length()} route(s) for a rule")
        return out.toString()
    }
}
