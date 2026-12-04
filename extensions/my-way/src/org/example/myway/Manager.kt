package org.example.myway

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import kav.kavapp.api.Kav
import org.json.JSONObject

/** The screen where rules are made and edited: a list, and a form for one rule. Used as a page and in Settings. */
class Manager(private val kav: Kav, private val rules: Rules, private val l: L) {

    fun view(context: Context, scroll: Boolean): View {
        val root = FrameLayout(context)
        showList(context, root)
        if (!scroll) return root
        return ScrollView(context).apply {
            isFillViewport = true
            addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun column(context: Context): LinearLayout = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    private fun add(context: Context, col: LinearLayout, v: View) {
        val gap = (kav.ui().dp("gap2") * context.resources.displayMetrics.density).toInt()
        col.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = gap })
    }

    private fun summary(r: Rule): String {
        val parts = ArrayList<String>()
        if (!r.enabled) parts.add(l.t("Off", "כבוי"))
        r.changeAt?.let { parts.add(l.t("change at ${it.name}", "החלפה ב${it.name}")) }
        val lines = r.lineList()
        if (lines.isNotEmpty()) parts.add(l.t("line ${lines.joinToString(", ")}", "קו ${lines.joinToString(", ")}"))
        return parts.joinToString(" · ").ifEmpty { l.t("No conditions yet", "אין עדיין תנאים") }
    }

    private fun showList(context: Context, root: FrameLayout) {
        val ui = kav.ui()
        root.removeAllViews()
        val col = column(context)
        add(context, col, ui.header(context, l.t("Your rules", "הכללים שלכם")))
        add(
            context, col,
            ui.row(
                context, "info",
                l.t("How it works", "איך זה עובד"),
                l.t(
                    "For trips a rule is about, routes that don't change at its stop or don't use its lines are hidden, with the reason shown.",
                    "בנסיעות שכלל עוסק בהן, מסלולים שלא מחליפים בתחנה שלו או לא משתמשים בקווים שלו מוסתרים, עם הסיבה."
                ),
                null,
            )
        )
        if (rules.all.isEmpty()) {
            add(context, col, ui.row(context, "list", l.t("No rules yet", "אין עדיין כללים"), l.t("Add one below.", "הוסיפו אחד למטה."), null))
        }
        for (r in rules.all) {
            add(context, col, ui.row(context, if (r.enabled) "check" else "clock", r.title(l), summary(r)) { showEditor(context, root, Rule.from(r.toJson())) })
        }
        add(context, col, ui.button(context, l.t("Add a rule", "הוספת כלל"), true) { showEditor(context, root, Rule()) })
        root.addView(col)
    }

    private fun showEditor(context: Context, root: FrameLayout, rule: Rule) {
        val ui = kav.ui()
        root.removeAllViews()
        val col = column(context)
        val existing = rules.has(rule.id)

        add(context, col, ui.iconButton(context, "back", l.t("Back", "חזרה")) { showList(context, root) })
        add(context, col, ui.header(context, if (existing) l.t("Edit rule", "עריכת כלל") else l.t("New rule", "כלל חדש")))
        add(context, col, ui.textField(context, rule.name, l.t("Name (optional)", "שם (לא חובה)")) { rule.name = it })

        // The trip the rule is about.
        add(context, col, ui.header(context, l.t("For trips", "לנסיעות")))
        add(context, col, placeRow(context, root, rule, "pin", l.t("From", "מוצא"), l.t("Any place", "כל מקום"), { rule.from }, { rule.from = it }))
        add(context, col, placeRow(context, root, rule, "pin", l.t("To", "יעד"), l.t("Any place", "כל מקום"), { rule.to }, { rule.to = it }))
        add(context, col, ui.switchRow(context, l.t("Same on the way back", "אותו הדבר בדרך חזרה"), l.t("Also applies to trips from the end to the start", "חל גם על נסיעות מהיעד למוצא"), rule.bothWays) { rule.bothWays = it })

        // What the route must do.
        add(context, col, ui.header(context, l.t("The route must", "המסלול חייב")))
        add(context, col, placeRow(context, root, rule, "star", l.t("Change at", "להחליף ב"), l.t("No particular stop", "בלי תחנה מסוימת"), { rule.changeAt }, { rule.changeAt = it }))
        add(context, col, ui.switchRow(context, l.t("Also show routes with no change", "להציג גם מסלולים בלי החלפה"), l.t("Only matters when a change stop is chosen", "רלוונטי רק כשנבחרה תחנת החלפה"), rule.allowDirect) { rule.allowDirect = it })
        add(context, col, ui.textField(context, rule.lines, l.t("Use line (e.g. 18, 480)", "להשתמש בקו (למשל 18, 480)")) { rule.lines = it })

        add(context, col, ui.switchRow(context, l.t("Rule is on", "הכלל פעיל"), null, rule.enabled) { rule.enabled = it })

        add(context, col, ui.button(context, l.t("Save", "שמירה"), true) {
            if (rule.changeAt == null && rule.lineList().isEmpty()) {
                ui.dialog(
                    context,
                    l.t("Nothing to enforce", "אין מה לאכוף"),
                    l.t("Choose a stop to change at, or a line to use.", "בחרו תחנה להחלפה או קו לנסיעה."),
                    "OK",
                ) {}
            } else {
                if (rule.name.isBlank()) rule.name = rule.autoName(l)
                rules.upsert(rule)
                showList(context, root)
            }
        })
        if (existing) {
            add(context, col, ui.button(context, l.t("Delete rule", "מחיקת הכלל"), false) {
                ui.dialog(
                    context,
                    l.t("Delete this rule?", "למחוק את הכלל?"),
                    rule.title(l),
                    l.t("Delete", "מחיקה"),
                ) {
                    rules.delete(rule.id)
                    showList(context, root)
                }
            })
        }
        root.addView(col)
    }

    /** A row that opens Kav's place search (stops and stations too), with a Clear chip once something is chosen. */
    private fun placeRow(
        context: Context, root: FrameLayout, rule: Rule, icon: String, title: String, none: String,
        get: () -> Place?, set: (Place?) -> Unit,
    ): View {
        val ui = kav.ui()
        val col = column(context)
        col.addView(
            ui.row(context, icon, title, get()?.name?.ifEmpty { null } ?: none) {
                kav.pickPlace { json ->
                    if (json != null) {
                        set(Place.from(JSONObject(json)))
                        showEditor(context, root, rule)
                    }
                }
            }
        )
        if (get() != null) {
            col.addView(ui.chip(context, l.t("Clear", "ניקוי"), false) {
                set(null)
                showEditor(context, root, rule)
            })
        }
        return col
    }
}
