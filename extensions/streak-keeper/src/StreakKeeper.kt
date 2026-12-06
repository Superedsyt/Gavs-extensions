package org.kavext.streak

import android.content.Context
import android.graphics.Typeface
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import kav.kavapp.api.Kav
import kav.kavapp.api.KavExtension
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class StreakKeeper : KavExtension {
    override fun start(kav: Kav) {
        val prefs = kav.context().getSharedPreferences("streak_keeper_v2", Context.MODE_PRIVATE)
        kav.onTrip { raw ->
            try {
                val e = JSONObject(raw)
                if (e.optString("event") == "end" && e.optString("reason") == "arrived") {
                    val key = dayKey(System.currentTimeMillis())
                    val counts = readCounts(prefs)
                    counts.put(key, counts.optInt(key, 0) + 1)
                    prefs.edit().putString("trip_counts", counts.toString()).apply()
                }
            } catch (t: Throwable) { kav.log("Streak record error: ${t.javaClass.simpleName}") }
        }
        kav.card("home") { c, _ ->
            val d = c.resources.displayMetrics.density
            fun dp(v: Int) = (v * d).toInt()
            val counts = readCounts(prefs)
            val goal = prefs.getInt("daily_goal", 1).coerceIn(1, 5)
            val days = qualifyingDays(counts, goal)
            val root = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(16), dp(16), dp(16))
            }
            root.addView(TextView(c).apply {
                text = "Streak Keeper"; textSize = 17f; setTypeface(typeface, Typeface.BOLD)
            })
            root.addView(TextView(c).apply {
                text = "${currentStreak(days)}-day streak"; textSize = 24f
                setTypeface(typeface, Typeface.BOLD); setPadding(0, dp(5), 0, 0)
            })
            root.addView(TextView(c).apply {
                var total = 0
val keys = counts.keys()

while (keys.hasNext()) {
    total += counts.optInt(keys.next(), 0)
}
                text = "Best: ${bestStreak(days)} days  •  $total completed trips"
                textSize = 13f
            })
            root.addView(TextView(c).apply {
                text = "Settings · daily goal (1–5 arrived trips)"
                textSize = 13f; setPadding(0, dp(12), 0, dp(3))
            })
            val field = EditText(c).apply {
                inputType = InputType.TYPE_CLASS_NUMBER; setSingleLine(true); setText(goal.toString())
                hint = "Trips needed each day"
            }
            root.addView(field)
            root.addView(Button(c).apply {
                text = "Save daily goal"
                setOnClickListener {
                    val n = field.text.toString().toIntOrNull()
                    if (n == null || n !in 1..5) field.error = "Enter 1 to 5"
                    else { prefs.edit().putInt("daily_goal", n).apply(); text = "Saved — reopen card to refresh" }
                }
            })
            root.addView(TextView(c).apply {
                text = "Only days meeting the daily target count toward the streak. Trip tracking must be enabled."
                textSize = 12f; setPadding(0, dp(6), 0, 0)
            })
            root
        }
    }

    private fun readCounts(p: android.content.SharedPreferences): JSONObject {
        p.getString("trip_counts", null)?.let { try { return JSONObject(it) } catch (_: Throwable) {} }
        val old = JSONObject()
        (p.getStringSet("completed_days", emptySet()) ?: emptySet()).forEach { old.put(it, 1) }
        if (old.length() > 0) p.edit().putString("trip_counts", old.toString()).apply()
        return old
    }
    private fun qualifyingDays(counts: JSONObject, goal: Int): Set<String> {
        val out = HashSet<String>(); val it = counts.keys()
        while (it.hasNext()) { val k = it.next(); if (counts.optInt(k, 0) >= goal) out.add(k) }
        return out
    }
    private fun dayKey(t: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getDefault()
    }.format(Date(t))
    private fun currentStreak(days: Set<String>): Int {
        val c = Calendar.getInstance()
        if (!days.contains(dayKey(c.timeInMillis))) c.add(Calendar.DAY_OF_YEAR, -1)
        var n = 0
        while (days.contains(dayKey(c.timeInMillis))) { n++; c.add(Calendar.DAY_OF_YEAR, -1) }
        return n
    }
    private fun bestStreak(days: Set<String>): Int {
        if (days.isEmpty()) return 0
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getDefault() }
        val sorted = days.mapNotNull { try { fmt.parse(it) } catch (_: Throwable) { null } }.sorted()
        var best = 0; var run = 0; var prev: Calendar? = null
        for (date in sorted) {
            val cur = Calendar.getInstance().apply { time = date }
            val p = prev
            if (p != null) {
                val next = (p.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
                run = if (next.get(Calendar.YEAR) == cur.get(Calendar.YEAR) &&
                    next.get(Calendar.DAY_OF_YEAR) == cur.get(Calendar.DAY_OF_YEAR)) run + 1 else 1
            } else run = 1
            best = maxOf(best, run); prev = cur
        }
        return best
    }
}
