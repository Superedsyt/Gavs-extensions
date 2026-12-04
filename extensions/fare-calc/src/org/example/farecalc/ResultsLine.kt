package org.example.farecalc

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.View
import android.widget.TextView
import kav.kavapp.api.Kav
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ResultsLine(private val kav: Kav, private val l: L) {
    private val main = Handler(Looper.getMainLooper())

    private fun clock(sec: Long): String {
        val twelve = try {
            JSONObject(kav.prefs()).optInt("clock", 24) == 12
        } catch (e: Exception) {
            false
        }
        return SimpleDateFormat(if (twelve) "h:mm a" else "HH:mm", Locale.getDefault()).format(Date(sec * 1000))
    }

    private fun shekels(v: Double) = "₪" + String.format(Locale.US, "%.2f", v)

    /** Under the cost: how the route compares with the alternatives of its search. */
    private fun comparison(e: Est): String {
        val s = Compare.find(e.sig)
        if (s == null || s.ests.size < 2) {
            return if (e.known) l.t("Fare from the planner", "התעריף מהמתכנן") else l.t("Estimated from your prices", "הערכה לפי המחירים שלכם")
        }
        val n = s.ests.size
        if (s.allSame) return l.t("Same fare on all $n routes", "אותו תעריף בכל $n המסלולים")
        val parts = ArrayList<String>()
        if (e.cost <= s.cheapest.cost + 0.005) {
            parts.add(l.t("Cheapest of $n", "הזול ביותר מבין $n"))
        } else {
            parts.add(l.t("+${shekels(e.cost - s.cheapest.cost)} vs cheapest", "+${shekels(e.cost - s.cheapest.cost)} לעומת הזול"))
            val sooner = (s.cheapest.arr - e.arr) / 60
            when {
                sooner >= 1 -> parts.add(l.t("$sooner min sooner", "מגיע $sooner דק׳ קודם"))
                sooner <= -1 -> parts.add(l.t("${-sooner} min later", "מגיע ${-sooner} דק׳ אחר כך"))
            }
        }
        if (e.sig == s.fastest.sig && e.cost > s.cheapest.cost + 0.005) parts.add(l.t("Fastest", "המהיר ביותר"))
        return parts.joinToString(" · ")
    }

    private fun lineText(e: Est): String =
        "${FareMath.money(e, l)} · ${FareMath.bandName(e.band, l)}\n${comparison(e)}"

    private fun muted(context: Context): Int {
        val ta = context.obtainStyledAttributes(intArrayOf(android.R.attr.textColorSecondary))
        val c = ta.getColor(0, 0)
        ta.recycle()
        return if (c != 0) c else 0xFF8A8A8A.toInt()
    }

    /** The results line. Null for a route with no ride. Takes the fare from the planner when it gave one. */
    fun create(context: Context, about: String): View? {
        val route = JSONObject(about).optJSONObject("trip") ?: return null
        val prices = Prices.read(kav)
        val est = FareMath.estimate(route, prices) ?: return null

        val tv = TextView(context).apply {
            textSize = 13f
            setTextColor(muted(context))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            text = lineText(est)
            val pad = (6 * resources.displayMetrics.density).toInt()
            setPadding(0, pad, 0, pad)
        }
        tv.setOnClickListener { kav.ui().sheet(context, l.t("Fares compared", "השוואת תעריפים"), kav.ui().blocks(context, sheetJson(est))) }

        // The annotator may still be working this search out when the card is made: look again for a moment.
        var tries = 0
        val check = object : Runnable {
            override fun run() {
                val s = Compare.find(est.sig)
                if (s != null) {
                    tv.text = lineText(est)
                } else if (++tries < 8) {
                    main.postDelayed(this, 300)
                }
            }
        }
        if (Compare.find(est.sig) == null) main.postDelayed(check, 300)
        return tv
    }

    /** Every route of the search, cheapest first. */
    private fun sheetJson(mine: Est): String {
        val s = Compare.find(mine.sig)
        val all = s?.ests ?: listOf(mine)
        val blocks = JSONArray()
        val sorted = all.sortedWith(compareBy<Est>({ it.cost }, { it.arr }))
        for (e in sorted) {
            val title = "${clock(e.dep)} → ${clock(e.arr)}"
            val sub = listOf(e.lines.takeIf { it.isNotEmpty() }?.let { l.t("line $it", "קו $it") }, FareMath.bandName(e.band, l))
                .filterNotNull().joinToString(" · ")
            blocks.put(
                JSONObject().put("type", "row")
                    .put("icon", if (e.sig == mine.sig) "check" else if (e.train) "train" else "bus")
                    .put("title", title).put("subtitle", sub).put("value", FareMath.money(e, l))
            )
        }
        val sections = JSONArray()
        val head = JSONArray()
        if (s != null && s.ests.size >= 2) {
            head.put(JSONObject().put("type", "metric").put("label", l.t("Cheapest", "הזול ביותר")).put("value", FareMath.money(s.cheapest, l)))
            head.put(JSONObject().put("type", "metric").put("label", l.t("Most expensive", "היקר ביותר")).put("value", FareMath.money(s.ests.maxByOrNull { it.cost }!!, l)))
        }
        if (all.any { !it.known }) {
            head.put(
                JSONObject().put("type", "notice").put(
                    "text",
                    l.t(
                        "A ~ means the fare is estimated from the prices in this extension's settings. Check them against your own tariff.",
                        "סימן ~ אומר שהתעריף מוערך לפי המחירים בהגדרות ההרחבה. בדקו אותם מול התעריף שלכם."
                    )
                )
            )
        }
        if (head.length() > 0) sections.put(JSONObject().put("blocks", head))
        sections.put(JSONObject().put("title", l.t("Alternatives, cheapest first", "חלופות, מהזולה ליקרה")).put("blocks", blocks))
        return JSONObject().put("title", l.t("Fares compared", "השוואת תעריפים")).put("sections", sections).toString()
    }
}
