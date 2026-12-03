package org.example.linelog

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import kav.kavapp.api.Kav
import org.json.JSONArray
import org.json.JSONObject

private fun JSONObject.str(key: String): String = if (isNull(key)) "" else optString(key)

/**
 * Listens to the trip the rider follows. It remembers the latest route and steps, and when the trip ends it logs the
 * rides that were actually taken: all of them when the rider arrived, the ones before the current step when they
 * ended it early.
 */
class Follower(private val kav: Kav, private val store: Store, private val l: L) {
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
        val rides = completedRides(arrived)
        trip = null
        steps = null
        stepIndex = -1
        if (rides.isEmpty()) return

        val fresh = store.add(rides)
        kav.log("logged ${rides.size} rides, ${fresh.size} new lines")
        if (fresh.isNotEmpty() && JSONObject(kav.settings()).optBoolean("toast", true)) celebrate(fresh)
    }

    private fun completedRides(arrived: Boolean): List<Ride> {
        val t = trip ?: return emptyList()
        val s = steps ?: return emptyList()
        val legs = t.optJSONArray("legs") ?: return emptyList()
        val dep = t.optLong("dep")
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
            val from = leg.optJSONObject("from")
            val to = leg.optJSONObject("to")
            out.add(
                Ride(
                    number = number,
                    mode = leg.optInt("mode", 3),
                    from = from?.str("name") ?: "",
                    to = to?.str("name") ?: "",
                    toLat = to?.optDouble("lat", 0.0) ?: 0.0,
                    toLon = to?.optDouble("lon", 0.0) ?: 0.0,
                    at = leg.optLong("dep", dep),
                    key = "$dep|$li|$number",
                )
            )
        }
        return out
    }

    private fun celebrate(fresh: List<String>) {
        val total = store.entries().size
        val names = fresh.joinToString(", ")
        val msg = if (fresh.size == 1) {
            l.t("New line collected: $names ($total in your log)", "קו חדש ביומן: $names ($total ביומן)")
        } else {
            l.t("New lines collected: $names ($total in your log)", "קווים חדשים ביומן: $names ($total ביומן)")
        }
        val app: Context = kav.context()
        Handler(Looper.getMainLooper()).post { Toast.makeText(app, msg, Toast.LENGTH_LONG).show() }
    }
}
