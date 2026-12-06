package org.example.rideyearbook

import java.util.Calendar
import java.util.TimeZone

class LineStat(val number: String, val mode: Int, var rides: Int = 0, var metres: Double = 0.0)

class Streak(val days: Int, val fromDay: Long, val toDay: Long)

/** Everything the yearbook says about the rides of one year (or all of them, with [year] null). */
class Stats(
    val year: Int?,
    val rides: Int,
    val trips: Int,
    val metres: Double,
    val seconds: Long,
    val lines: List<LineStat>,
    val stops: List<Pair<String, Int>>,
    val weekday: IntArray,
    val hour: IntArray,
    val longest: Ride?,
    val busiestDay: Pair<Long, Int>?,
    val streak: Streak?,
    val activeDays: Int,
    val walkMetres: Double,
    val modeRides: IntArray,
    val modeMetres: DoubleArray,
    val medianHour: Int,
) {
    val distinctLines: Int get() = lines.size
    val topLine: LineStat? get() = lines.firstOrNull()
}

object StatsMaker {
    /** The years that have rides, newest first. */
    fun years(rides: List<Ride>): List<Int> {
        val cal = Calendar.getInstance()
        return rides.map { cal.apply { timeInMillis = it.dep * 1000 }.get(Calendar.YEAR) }.distinct().sortedDescending()
    }

    /** Days since 1970 on the phone's own calendar, for finding runs of days. */
    fun epochDay(ms: Long, tz: TimeZone): Long = Math.floorDiv(ms + tz.getOffset(ms), 86_400_000L)

    fun modeIndex(mode: Int): Int = when (mode) {
        2 -> 1
        0, 1 -> 2
        else -> 0
    }

    fun make(allRides: List<Ride>, walks: List<Walk>, year: Int?): Stats {
        val tz = TimeZone.getDefault()
        val cal = Calendar.getInstance(tz)
        val rides = if (year == null) allRides else allRides.filter { cal.apply { timeInMillis = it.dep * 1000 }.get(Calendar.YEAR) == year }

        val lineMap = LinkedHashMap<String, LineStat>()
        val stopCounts = HashMap<String, Int>()
        val weekday = IntArray(7)
        val hour = IntArray(24)
        val modeRides = IntArray(3)
        val modeMetres = DoubleArray(3)
        val dayCounts = HashMap<Long, Int>()
        val hours = ArrayList<Int>()
        var metres = 0.0
        var seconds = 0L
        var longest: Ride? = null

        for (r in rides) {
            val ms = r.dep * 1000
            cal.timeInMillis = ms
            weekday[cal.get(Calendar.DAY_OF_WEEK) - 1]++
            val h = cal.get(Calendar.HOUR_OF_DAY)
            hour[h]++
            hours.add(h)
            val day = epochDay(ms, tz)
            dayCounts[day] = (dayCounts[day] ?: 0) + 1

            val mi = modeIndex(r.mode)
            modeRides[mi]++
            modeMetres[mi] += r.metres
            metres += r.metres
            seconds += Math.max(0L, r.arr - r.dep)

            val lk = "$mi|${r.number}"
            val ls = lineMap.getOrPut(lk) { LineStat(r.number, r.mode) }
            ls.rides++
            ls.metres += r.metres
            if (r.fromName.isNotEmpty()) stopCounts[r.fromName] = (stopCounts[r.fromName] ?: 0) + 1
            if (longest == null || r.metres > longest.metres) longest = r
        }

        val lines = lineMap.values.sortedWith(compareByDescending<LineStat> { it.rides }.thenByDescending { it.metres })
        val stops = stopCounts.entries.sortedByDescending { it.value }.map { it.key to it.value }

        val busiest = dayCounts.entries.maxByOrNull { it.value }?.let { it.key to it.value }
        var streak: Streak? = null
        run {
            val days = dayCounts.keys.sorted()
            var start = 0
            for (i in days.indices) {
                if (i + 1 == days.size || days[i + 1] != days[i] + 1) {
                    val len = i - start + 1
                    if (streak == null || len > streak!!.days) streak = Streak(len, days[start], days[i])
                    start = i + 1
                }
            }
        }

        val walkM = walks.filter {
            year == null || cal.apply { timeInMillis = it.at * 1000 }.get(Calendar.YEAR) == year
        }.sumOf { it.metres }
        hours.sort()

        return Stats(
            year = year, rides = rides.size, trips = rides.map { it.trip }.distinct().size, metres = metres, seconds = seconds,
            lines = lines, stops = stops, weekday = weekday, hour = hour, longest = longest,
            busiestDay = busiest, streak = streak, activeDays = dayCounts.size, walkMetres = walkM,
            modeRides = modeRides, modeMetres = modeMetres, medianHour = if (hours.isEmpty()) 12 else hours[hours.size / 2],
        )
    }

    /** One line about the rider, from the first rule that fits. */
    fun personality(s: Stats, l: L): String {
        if (s.rides < 5) return l.t("Just getting started", "רק מתחילים")
        val rail = s.modeRides[1] + s.modeRides[2]
        val weekend = s.weekday[5] + s.weekday[6]
        val top = s.topLine
        return when {
            rail * 100 >= s.rides * 40 -> l.t("Rail regular", "נוסע רכבות קבוע")
            s.distinctLines >= 20 -> l.t("Network explorer", "חוקר רשת")
            top != null && top.rides * 100 >= s.rides * 50 -> l.t("Loyal to one line", "נאמן לקו אחד")
            s.medianHour < 8 -> l.t("Early bird", "ציפור בוקר")
            s.medianHour >= 21 || s.medianHour < 4 -> l.t("Night owl", "ינשוף לילה")
            weekend * 100 >= s.rides * 40 -> l.t("Weekend wanderer", "משוטט סוף שבוע")
            (s.rides - weekend) * 100 >= s.rides * 85 -> l.t("Weekday commuter", "נוסע ימי חול")
            else -> l.t("Steady rider", "נוסע יציב")
        }
    }
}
