package org.example.linelog

import android.content.Context
import android.view.View
import android.widget.LinearLayout
import kav.kavapp.api.Kav
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date

private val TIERS = listOf(
    1 to ("Newcomer" to "מתחיל"),
    5 to ("Regular" to "נוסע קבוע"),
    12 to ("Commuter" to "נוסע יומיומי"),
    25 to ("Network nerd" to "חנון רשת"),
    50 to ("Line legend" to "אגדת קווים"),
)

class Screens(private val kav: Kav, private val store: Store, private val l: L) {

    private fun rank(lines: Int): String? =
        TIERS.lastOrNull { lines >= it.first }?.second?.let { l.t(it.first, it.second) }

    private fun nextGoal(lines: Int): String? {
        val next = TIERS.firstOrNull { lines < it.first } ?: return null
        val name = l.t(next.second.first, next.second.second)
        val more = next.first - lines
        return l.t("$more more ${if (more == 1) "line" else "lines"} to $name", "עוד $more ${if (more == 1) "קו" else "קווים"} ל$name")
    }

    private fun ridesText(n: Int) =
        if (n == 1) l.t("1 ride", "נסיעה אחת") else l.t("$n rides", "$n נסיעות")

    private fun block(type: String) = JSONObject().put("type", type)

    /** The whole log as one of Kav's own screens. */
    fun logView(context: Context): View = kav.ui().blocks(context, logJson())

    fun logJson(): String {
        val all = store.entries()
        val sections = JSONArray()
        val summary = JSONArray()

        if (all.isEmpty()) {
            summary.put(
                block("notice").put(
                    "text",
                    l.t(
                        "Nothing here yet. Follow a trip in Kav (Start on a trip's page) and its lines land here when you arrive. " +
                            "If nothing appears, switch on \"Follow your trips\" on this extension's page in Settings.",
                        "עדיין אין כאן כלום. עקבו אחרי נסיעה ב-Kav (התחלה בדף הנסיעה) והקווים שלה יתווספו כשתגיעו. " +
                            "אם לא קורה כלום, הפעילו \"מעקב אחרי הנסיעות\" בדף ההרחבה בהגדרות."
                    )
                )
            )
        } else {
            summary.put(block("metric").put("label", l.t("Lines collected", "קווים שנאספו")).put("value", all.size.toString()))
            summary.put(block("metric").put("label", l.t("Rides logged", "נסיעות ביומן")).put("value", all.sumOf { it.rides }.toString()))
            rank(all.size)?.let {
                summary.put(block("text").put("text", l.t("Rank: $it", "דרגה: $it")).put("style", "title"))
            }
            nextGoal(all.size)?.let { summary.put(block("text").put("text", it).put("style", "caption")) }
        }
        sections.put(JSONObject().put("blocks", summary))

        val groups = listOf(
            "bus" to l.t("Buses", "אוטובוסים"),
            "train" to l.t("Trains", "רכבות"),
            "rail" to l.t("Light rail and metro", "רכבת קלה ומטרו"),
        )
        val fmt = DateFormat.getDateInstance(DateFormat.MEDIUM)
        for ((kind, title) in groups) {
            val rows = all.filter { it.kind == kind }
                .sortedWith(compareByDescending<Entry> { it.rides }.thenByDescending { it.last })
                .take(150)
            if (rows.isEmpty()) continue
            val blocks = JSONArray()
            for (e in rows) {
                val last = if (e.from.isNotEmpty() && e.to.isNotEmpty()) "${e.from} → ${e.to}" else ""
                val date = if (e.last > 0) fmt.format(Date(e.last * 1000)) else ""
                val subtitle = listOf(last, date).filter { it.isNotEmpty() }.joinToString(" · ")
                val row = block("row")
                    .put("icon", if (kind == "bus") "bus" else "train")
                    .put("title", l.t("Line ", "קו ") + e.number)
                    .put("value", ridesText(e.rides))
                if (subtitle.isNotEmpty()) row.put("subtitle", subtitle)
                // Tap a line to plan a trip to where you last took it.
                if (e.toLat != 0.0 || e.toLon != 0.0) {
                    row.put("action", JSONObject().put("plan", JSONObject().put("lat", e.toLat).put("lon", e.toLon).put("name", e.to)))
                }
                blocks.put(row)
            }
            sections.put(JSONObject().put("title", "$title (${rows.size})").put("blocks", blocks))
        }

        return JSONObject().put("title", l.t("Line Log", "יומן קווים")).put("sections", sections).toString()
    }

    /** The card on Home: the count and rank, opening the log in a sheet. */
    fun homeCard(context: Context): View {
        val ui = kav.ui()
        val all = store.entries()
        val title = l.t("Line Log", "יומן קווים")
        val subtitle = if (all.isEmpty()) {
            l.t("Follow a trip to collect your first line", "עקבו אחרי נסיעה כדי לאסוף את הקו הראשון")
        } else {
            val lines = all.size
            val rides = all.sumOf { it.rides }
            val head = l.t("$lines ${if (lines == 1) "line" else "lines"} · $rides ${if (rides == 1) "ride" else "rides"}",
                "$lines ${if (lines == 1) "קו" else "קווים"} · $rides ${if (rides == 1) "נסיעה" else "נסיעות"}")
            rank(lines)?.let { "$head · $it" } ?: head
        }
        return ui.card(context, ui.row(context, "list", title, subtitle) {
            ui.sheet(context, title, logView(context))
        })
    }

    /** Under the declared settings: the one thing Kav can't draw, a button that erases the log. */
    fun settingsView(context: Context): View {
        val ui = kav.ui()
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        col.addView(
            ui.row(
                context, "delete",
                l.t("Erase my log", "מחיקת היומן"),
                l.t("Removes every line and ride from this phone", "מסיר מהטלפון את כל הקווים והנסיעות"),
            ) {
                ui.dialog(
                    context,
                    l.t("Erase your log?", "למחוק את היומן?"),
                    l.t("Every line and ride you collected is deleted. This can't be undone.", "כל הקווים והנסיעות שאספתם יימחקו. אי אפשר לבטל."),
                    l.t("Erase", "מחיקה"),
                ) { store.clear() }
            }
        )
        return col
    }
}
