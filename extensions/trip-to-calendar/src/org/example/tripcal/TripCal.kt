package org.example.tripcal

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.widget.LinearLayout
import kav.kavapp.api.Kav
import kav.kavapp.api.KavExtension
import org.json.JSONObject

class TripCal : KavExtension {
    override fun start(kav: Kav) {
        val kavL = L(kav.locale() == "he")

        fun settings(): JSONObject = try { JSONObject(kav.settings()) } catch (e: Exception) { JSONObject() }
        fun twelve(): Boolean = try { JSONObject(kav.prefs()).optInt("clock", 24) == 12 } catch (e: Exception) { false }

        fun launch(context: Context, intent: Intent, what: String) {
            try {
                if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                kav.ui().dialog(context, what, kavL.t("No app on this phone can do that.", "אין בטלפון אפליקציה שיכולה לעשות את זה."), "OK") {}
            }
        }

        kav.card("trip") { context, about ->
            try {
                val route = JSONObject(about).optJSONObject("trip") ?: return@card null
                val sum = Summary.of(route) ?: return@card null
                val ui = kav.ui()

                val calendar = ui.row(context, "calendar", kavL.t("Add to calendar", "הוספה ליומן"), kavL.t("Opens your calendar with the trip filled in", "פותח את היומן עם הנסיעה מלאה")) {
                    // The calendar is written in Kav's language: it is the rider's own.
                    val intent = Intent(Intent.ACTION_INSERT).apply {
                        data = CalendarContract.Events.CONTENT_URI
                        putExtra(CalendarContract.Events.TITLE, Words.title(sum, kavL))
                        putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, sum.dep * 1000)
                        putExtra(CalendarContract.EXTRA_EVENT_END_TIME, Math.max(sum.arr, sum.dep + 60) * 1000)
                        if (sum.from.isNotEmpty()) putExtra(CalendarContract.Events.EVENT_LOCATION, sum.from)
                        putExtra(CalendarContract.Events.DESCRIPTION, Words.text(sum, kavL, true, twelve()))
                    }
                    launch(context, intent, kavL.t("Add to calendar", "הוספה ליומן"))
                }
                val share = ui.row(context, "list", kavL.t("Share this trip", "שיתוף הנסיעה"), kavL.t("As text, in a message or any app", "כטקסט, בהודעה או בכל אפליקציה")) {
                    val s = settings()
                    val lang = s.optString("share_lang", "kav")
                    val l = when (lang) { "en" -> L(false); "he" -> L(true); else -> kavL }
                    val body = Words.text(sum, l, s.optString("detail", "full") == "full", twelve())
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, body)
                        putExtra(Intent.EXTRA_SUBJECT, Words.title(sum, l))
                    }
                    launch(context, Intent.createChooser(send, null), kavL.t("Share this trip", "שיתוף הנסיעה"))
                }
                val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
                col.addView(calendar)
                col.addView(share)
                ui.card(context, col)
            } catch (t: Throwable) {
                kav.log("trip card failed: $t")
                null
            }
        }
        kav.log("Trip to Calendar started")
    }
}
