package org.example.rideyearbook

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.CheckBox
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.app.AlertDialog
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import kav.kavapp.api.Kav
import java.text.DateFormat
import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.Date

/** The yearbook page, the sheet from Home's card and the Home card itself. */
class Screens(private val kav: Kav, private val store: Store, private val l: L) {
    private val main = Handler(Looper.getMainLooper())

    /** 0 means all time; else the year shown. -1 until first shown, then chosen by the rider. */
    private var selected = -1
    private val settings = kav.context().getSharedPreferences("ride_yearbook_settings", Context.MODE_PRIVATE)
    private val showWalking: Boolean get() = settings.getBoolean("show_walking", true)
    private val showPersonality: Boolean get() = settings.getBoolean("show_personality", true)
    private val showTopStops: Boolean get() = settings.getBoolean("show_top_stops", true)
    private val topLimit: Int get() = settings.getInt("top_limit", 5).coerceIn(3, 10)
    private val defaultAllTime: Boolean get() = settings.getBoolean("default_all_time", false)

    private fun pick(rides: List<Ride>): Int {
        val years = StatsMaker.years(rides)
        val now = Calendar.getInstance().get(Calendar.YEAR)
        return if (years.isEmpty()) 0 else if (defaultAllTime) 0 else if (years.contains(now)) now else years.first()
    }

    private fun px(context: Context, dp: Float) = (dp * context.resources.displayMetrics.density).toInt()

    private fun add(context: Context, col: LinearLayout, v: View, topDp: Float = 8f) {
        col.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(context, topDp) })
    }

    private fun weekdayNames(): List<String> {
        val names = DateFormatSymbols.getInstance(l.locale).shortWeekdays // index 1 = Sunday
        return (1..7).map { names[it].take(3) }
    }

    private fun dayText(epochDay: Long): String =
        DateFormat.getDateInstance(DateFormat.MEDIUM, l.locale).format(Date(epochDay * 86_400_000L + 12 * 3_600_000L - java.util.TimeZone.getDefault().rawOffset))

    // ---- the page ---------------------------------------------------------------------------------------------

    fun page(context: Context, scroll: Boolean = true): View {
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val p = px(context, 16f)
            setPadding(p, p, p, p)
        }
        fill(context, col)
        if (!scroll) return col
        return ScrollView(context).apply {
            isFillViewport = true
            addView(col, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun fill(context: Context, col: LinearLayout) {
        col.removeAllViews()
        try {
            build(context, col)
        } catch (t: Throwable) {
            kav.log("yearbook failed: $t")
            add(context, col, kav.ui().row(context, "warning", l.t("Couldn't show the yearbook", "אי אפשר להציג את הדף"), null, null))
        }
    }

    private fun build(context: Context, col: LinearLayout) {
        val ui = kav.ui()
        val rides = store.rides()
        if (selected == -1) selected = pick(rides)
        add(context, col, ui.header(context, l.t("Your year in rides", "השנה שלכם בנסיעות")), 0f)
        add(context, col, ui.button(context, l.t("Yearbook settings", "הגדרות השנה בנסיעות"), false) {
            showSettings(context, col)
        }, 4f)

        if (rides.isEmpty()) {
            add(
                context, col,
                ui.row(
                    context, "info", l.t("Nothing counted yet", "עדיין לא נספר כלום"),
                    l.t(
                        "Ride Yearbook counts the trips you follow in Kav. Open this extension's page in Settings and switch on \"Follow your trips\", then press Start on a trip's page. It starts from that day.",
                        "שנה בנסיעות סופר את הנסיעות שאתם עוקבים אחריהן ב-Kav. פתחו את דף ההרחבה בהגדרות והפעילו \"מעקב אחרי הנסיעות\", ואז לחצו התחלה בדף נסיעה. הספירה מתחילה מאותו יום."
                    ),
                    null,
                )
            )
            return
        }
        if (selected != 0 && StatsMaker.years(rides).none { it == selected }) selected = pick(rides)

        // The year to look at.
        val chips = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        for (y in StatsMaker.years(rides)) {
            chips.addView(ui.chip(context, y.toString(), selected == y) { selected = y; fill(context, col) })
        }
        chips.addView(ui.chip(context, l.t("All time", "הכול"), selected == 0) { selected = 0; fill(context, col) })
        val scrollChips = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; addView(chips) }
        add(context, col, scrollChips)

        val s = StatsMaker.make(rides, store.walks(), if (selected == 0) null else selected)
        if (s.rides == 0) {
            add(context, col, ui.row(context, "info", l.t("No rides in that year", "אין נסיעות בשנה הזו"), null, null))
            return
        }

        // The picture to share.
        val bmp = Poster.draw(l, s, showPersonality, showTopStops)
        val image = ImageView(context).apply {
            setImageBitmap(bmp)
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = l.t("Your year in rides, as a picture", "השנה שלכם בנסיעות, כתמונה")
        }
        add(context, col, image, 12f)
        val name = "ride-yearbook-" + (s.year?.toString() ?: "all-time")
        val words = l.t(
            "My ${s.year ?: "all-time"} in rides: ${l.count(s.rides)} rides, ${l.km(s.metres)} km, ${l.count(s.distinctLines)} lines.",
            "הנסיעות שלי ${s.year ?: "מאז ומתמיד"}: ${l.count(s.rides)} נסיעות, ${l.km(s.metres)} ק״מ, ${l.count(s.distinctLines)} קווים."
        )
        val buttons = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        buttons.addView(ui.button(context, l.t("Share", "שיתוף"), true) { shareIt(context, bmp, name, words) })
        buttons.addView(ui.button(context, l.t("Save to gallery", "שמירה בגלריה"), false) { saveIt(context, bmp, name) })
        add(context, col, buttons, 10f)

        // The numbers.
        add(context, col, ui.header(context, l.t("Highlights", "עיקרי השנה")), 16f)
        add(context, col, ui.row(context, "list", l.t("${l.count(s.rides)} rides", "${l.count(s.rides)} נסיעות"),
            l.t("in ${l.count(s.trips)} trips on ${l.count(s.activeDays)} days", "ב-${l.count(s.trips)} מסעות ב-${l.count(s.activeDays)} ימים"), null))
        add(context, col, ui.row(context, "map", l.t("${l.km(s.metres)} km on board", "${l.km(s.metres)} ק״מ על הקו"),
            l.t("${l.hours(s.seconds)} hours · about ${l.count(Math.max(1, Math.round(s.metres / 60_000.0).toInt()))}× Tel Aviv to Jerusalem",
                "${l.hours(s.seconds)} שעות · בערך ${l.count(Math.max(1, Math.round(s.metres / 60_000.0).toInt()))} פעמים תל אביב-ירושלים"), null))
        s.topLine?.let {
            add(context, col, ui.row(context, if (it.mode == 3 || it.mode == -1) "bus" else "train", l.t("Top line: ${it.number}", "הקו המוביל: ${it.number}"),
                l.t("${l.count(it.rides)} rides · ${l.km(it.metres)} km", "${l.count(it.rides)} נסיעות · ${l.km(it.metres)} ק״מ"), null))
        }
        s.longest?.let {
            if (it.metres > 0) add(context, col, ui.row(context, "clock", l.t("Longest ride: ${l.km(it.metres)} km", "הנסיעה הארוכה: ${l.km(it.metres)} ק״מ"),
                l.t("line ${it.number}${if (it.fromName.isNotEmpty() && it.toName.isNotEmpty()) ", ${it.fromName} → ${it.toName}" else ""}",
                    "קו ${it.number}${if (it.fromName.isNotEmpty() && it.toName.isNotEmpty()) ", ${it.fromName} ← ${it.toName}" else ""}"), null))
        }
        if (showTopStops) s.stops.firstOrNull()?.let {
            add(context, col, ui.row(context, "pin", l.t("Top stop: ${it.first}", "התחנה המובילה: ${it.first}"), l.t("boarded ${l.count(it.second)} times", "עלייה ${l.count(it.second)} פעמים"), null))
        }
        s.busiestDay?.let {
            add(context, col, ui.row(context, "calendar", l.t("Busiest day: ${dayText(it.first)}", "היום העמוס: ${dayText(it.first)}"), l.t("${l.count(it.second)} rides", "${l.count(it.second)} נסיעות"), null))
        }
        s.streak?.let {
            if (it.days >= 2) add(context, col, ui.row(context, "star", l.t("Longest streak: ${it.days} days", "הרצף הארוך: ${it.days} ימים"), "${dayText(it.fromDay)} – ${dayText(it.toDay)}", null))
        }
        if (showWalking && s.walkMetres > 0) {
            add(context, col, ui.row(context, "walk", l.t("Walked ${l.km(s.walkMetres)} km", "הלכתם ${l.km(s.walkMetres)} ק״מ"), l.t("on trips you finished", "בנסיעות שסיימתם"), null))
        }
        if (showPersonality) add(context, col, ui.row(context, "heart", StatsMaker.personality(s, l), l.t("Your rider type", "סוג הנוסע שלכם"), null))

        // Tops.
        add(context, col, ui.header(context, l.t("Top lines", "הקווים המובילים")), 16f)
        for ((i, ln) in s.lines.take(topLimit).withIndex()) {
            add(context, col, ui.row(context, if (StatsMaker.modeIndex(ln.mode) == 0) "bus" else "train", "${i + 1}. " + l.t("Line ${ln.number}", "קו ${ln.number}"),
                l.t("${l.count(ln.rides)} rides · ${l.km(ln.metres)} km", "${l.count(ln.rides)} נסיעות · ${l.km(ln.metres)} ק״מ"), null), 4f)
        }
        if (showTopStops && s.stops.size > 1) {
            add(context, col, ui.header(context, l.t("Top stops", "התחנות המובילות")), 16f)
            for ((i, st) in s.stops.take(topLimit).withIndex()) {
                add(context, col, ui.row(context, "pin", "${i + 1}. ${st.first}", l.t("${l.count(st.second)} times", "${l.count(st.second)} פעמים"), null), 4f)
            }
        }

        // When you ride.
        val bar = ui.color("accent")
        val dim = ui.color("fillStrong")
        val txt = ui.color("textSecondary")
        val sp = ui.textSize("caption") * context.resources.displayMetrics.scaledDensity
        add(context, col, ui.header(context, l.t("Days of the week", "ימי השבוע")), 16f)
        add(context, col, BarsView(context, s.weekday, weekdayNames(), bar, dim, txt, sp), 4f)
        add(context, col, ui.header(context, l.t("Hours of the day", "שעות היום")), 12f)
        add(context, col, BarsView(context, s.hour, (0 until 24).map { if (it % 3 == 0) it.toString() else "" }, bar, dim, txt, sp), 4f)

        // How you ride.
        add(context, col, ui.header(context, l.t("How you ride", "איך אתם נוסעים")), 16f)
        val kinds = listOf(Triple(0, "bus", l.t("Buses", "אוטובוסים")), Triple(1, "train", l.t("Trains", "רכבות")), Triple(2, "train", l.t("Light rail and metro", "רכבת קלה ומטרו")))
        for ((i, icon, label) in kinds) {
            if (s.modeRides[i] > 0) {
                add(context, col, ui.row(context, icon, label, l.t("${l.count(s.modeRides[i])} rides · ${l.km(s.modeMetres[i])} km", "${l.count(s.modeRides[i])} נסיעות · ${l.km(s.modeMetres[i])} ק״מ"), null), 4f)
            }
        }

        // Counted since, and a way to start over.
        val first = rides.minByOrNull { it.dep }
        if (first != null) {
            add(context, col, ui.row(context, "info", l.t("Counted since ${DateFormat.getDateInstance(DateFormat.MEDIUM, l.locale).format(Date(first.dep * 1000))}", "נספר מאז ${DateFormat.getDateInstance(DateFormat.MEDIUM, l.locale).format(Date(first.dep * 1000))}"),
                l.t("Only trips you follow in Kav are counted. Distances follow each ride's road where Kav gives it.", "נספרות רק נסיעות שאתם עוקבים אחריהן ב-Kav. המרחקים לפי הדרך של כל נסיעה כשקיימת."), null), 16f)
        }
        add(context, col, ui.button(context, l.t("Erase my yearbook", "מחיקת הנתונים"), false) {
            ui.dialog(context, l.t("Erase your yearbook?", "למחוק את הנתונים?"), l.t("Every ride counted so far is deleted from this phone.", "כל הנסיעות שנספרו עד כה יימחקו מהטלפון."), l.t("Erase", "מחיקה")) {
                store.clear()
                selected = -1
                fill(context, col)
            }
        }, 12f)
    }

    // ---- settings --------------------------------------------------------------------------------------------

    private fun showSettings(context: Context, col: LinearLayout) {
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = px(context, 18f)
            setPadding(pad, pad, pad, pad)
        }
        val walking = CheckBox(context).apply {
            text = l.t("Show walking statistics", "הצגת נתוני הליכה")
            isChecked = showWalking
        }
        val personality = CheckBox(context).apply {
            text = l.t("Show rider personality", "הצגת אפיון הנוסע")
            isChecked = showPersonality
        }
        val stops = CheckBox(context).apply {
            text = l.t("Show top stops", "הצגת התחנות המובילות")
            isChecked = showTopStops
        }
        val allTime = CheckBox(context).apply {
            text = l.t("Open on All time by default", "פתיחה בתצוגת כל הזמנים")
            isChecked = defaultAllTime
        }
        val countLabel = android.widget.TextView(context).apply {
            text = l.t("Number of top lines/stops", "מספר קווים ותחנות מובילים")
            setPadding(0, px(context, 12f), 0, px(context, 4f))
        }
        val count = Spinner(context)
        val choices = listOf("3", "5", "10")
        count.adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, choices)
        count.setSelection(choices.indexOf(topLimit.toString()).coerceAtLeast(0))
        panel.addView(walking)
        panel.addView(personality)
        panel.addView(stops)
        panel.addView(allTime)
        panel.addView(countLabel)
        panel.addView(count)
        AlertDialog.Builder(context)
            .setTitle(l.t("Yearbook settings", "הגדרות השנה בנסיעות"))
            .setView(panel)
            .setNegativeButton(l.t("Cancel", "ביטול"), null)
            .setPositiveButton(l.t("Save", "שמירה")) { _, _ ->
                settings.edit()
                    .putBoolean("show_walking", walking.isChecked)
                    .putBoolean("show_personality", personality.isChecked)
                    .putBoolean("show_top_stops", stops.isChecked)
                    .putBoolean("default_all_time", allTime.isChecked)
                    .putInt("top_limit", choices[count.selectedItemPosition].toInt())
                    .apply()
                selected = -1
                fill(context, col)
            }
            .show()
    }

    // ---- picture actions --------------------------------------------------------------------------------------

    private fun saveIt(context: Context, bmp: android.graphics.Bitmap, name: String) {
        val ui = kav.ui()
        Thread {
            try {
                val uri = Poster.save(context, bmp, name)
                main.post {
                    val msg = if (uri != null) l.t("Saved to Pictures/Ride Yearbook.", "נשמר ב-Pictures/Ride Yearbook.") else l.t("Saving a picture needs Android 10 or newer.", "שמירת תמונה דורשת אנדרואיד 10 ומעלה.")
                    ui.dialog(context, l.t("Ride Yearbook", "שנה בנסיעות"), msg, "OK") {}
                }
            } catch (t: Throwable) {
                kav.log("save failed: $t")
            }
        }.start()
    }

    private fun shareIt(context: Context, bmp: android.graphics.Bitmap, name: String, words: String) {
        Thread {
            try {
                val uri = Poster.save(context, bmp, name)
                main.post {
                    try {
                        Poster.share(context, uri, words)
                    } catch (t: Throwable) {
                        kav.log("share failed: $t")
                    }
                }
            } catch (t: Throwable) {
                kav.log("share failed: $t")
            }
        }.start()
    }

    // ---- Home --------------------------------------------------------------------------------------------------

    /** A card on Home: this year in two numbers; tap for the whole yearbook in a sheet. */
    fun homeCard(context: Context): View {
        val ui = kav.ui()
        val rides = store.rides()
        val title = l.t("Ride Yearbook", "שנה בנסיעות")
        val subtitle: String
        if (rides.isEmpty()) {
            subtitle = l.t("Follow a trip to start your yearbook", "עקבו אחרי נסיעה כדי להתחיל")
        } else {
            val year = Calendar.getInstance().get(Calendar.YEAR)
            val inYear = StatsMaker.years(rides).contains(year)
            val s = StatsMaker.make(rides, emptyList(), if (inYear) year else null)
            val label = if (inYear) year.toString() else l.t("All time", "הכול")
            subtitle = l.t("$label: ${l.count(s.rides)} rides · ${l.km(s.metres)} km", "$label: ${l.count(s.rides)} נסיעות · ${l.km(s.metres)} ק״מ")
        }
        return ui.card(context, ui.row(context, "star", title, subtitle) {
            ui.sheet(context, title, page(context))
        })
    }
}
