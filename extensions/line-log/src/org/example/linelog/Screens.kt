package org.example.linelog

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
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

    private fun groups(): List<Pair<String, String>> = listOf(
        "bus" to l.t("Buses", "אוטובוסים"),
        "train" to l.t("Trains", "רכבות"),
        "rail" to l.t("Light rail and metro", "רכבת קלה ומטרו"),
    )

    /** Which type's submenu is open ("bus", "train" or "rail"); null until the log is first shown. */
    private var selected: String? = null

    /**
     * The log: a summary, a submenu with a chip for each type of transportation you've ridden, and under it the lines of
     * the chosen type in a list that scrolls on its own (its height is [heightFraction] of the screen, so it works the same
     * on the page and in the sheet from Home, whether or not Kav scrolls what holds it).
     */
    fun logView(context: Context, heightFraction: Float = 0.58f): View {
        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        render(context, root, heightFraction)
        return root
    }

    private fun render(context: Context, root: LinearLayout, heightFraction: Float) {
        val ui = kav.ui()
        root.removeAllViews()
        val all = store.entries()
        root.addView(ui.header(context, l.t("Line Log", "יומן קווים")))
        if (all.isEmpty()) {
            root.addView(ui.blocks(context, emptyJson()))
            return
        }

        val present = groups().filter { g -> all.any { it.kind == g.first } }
        if (selected == null || present.none { it.first == selected }) selected = present.first().first
        val kind = selected!!

        val rides = all.sumOf { it.rides }
        val extra = listOfNotNull(rank(all.size)?.let { l.t("Rank: $it", "דרגה: $it") }, nextGoal(all.size)).joinToString(" · ")
        root.addView(
            ui.row(
                context, "star",
                l.t("${all.size} lines · $rides rides", "${all.size} קווים · $rides נסיעות"),
                extra.ifEmpty { null }, null,
            )
        )

        // The submenu: one chip per type of transportation, each opening its own list.
        val chips = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        for ((k, label) in present) {
            val n = all.count { it.kind == k }
            chips.addView(ui.chip(context, "$label ($n)", kind == k) {
                selected = k
                render(context, root, heightFraction)
            })
        }
        root.addView(HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(chips)
        })

        // The chosen type's lines, in a box that scrolls.
        val height = (context.resources.displayMetrics.heightPixels * heightFraction).toInt()
        val list = ScrollView(context).apply {
            addView(
                ui.blocks(context, kindJson(all, kind, present.first { it.first == kind }.second)),
                ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
            )
        }
        root.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height))
    }

    private fun emptyJson(): String {
        val summary = JSONArray().put(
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
        return JSONObject().put("title", l.t("Line Log", "יומן קווים"))
            .put("sections", JSONArray().put(JSONObject().put("blocks", summary))).toString()
    }

    /** One type's page: its numbers, then its lines, most ridden first. */
    private fun kindJson(all: List<Entry>, kind: String, label: String): String {
        val mine = all.filter { it.kind == kind }
            .sortedWith(compareByDescending<Entry> { it.rides }.thenByDescending { it.last })
        val sections = JSONArray()
        val top = JSONArray()
            .put(block("metric").put("label", l.t("Lines", "קווים")).put("value", mine.size.toString()))
            .put(block("metric").put("label", l.t("Rides", "נסיעות")).put("value", mine.sumOf { it.rides }.toString()))
        sections.put(JSONObject().put("blocks", top))

        val fmt = DateFormat.getDateInstance(DateFormat.MEDIUM)
        val rows = JSONArray()
        for (e in mine.take(300)) {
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
            rows.put(row)
        }
        sections.put(JSONObject().put("title", l.t("$label, most ridden first", "$label, מהנפוץ ביותר")).put("blocks", rows))
        return JSONObject().put("title", label).put("sections", sections).toString()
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
            ui.sheet(context, title, logView(context, 0.5f))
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
