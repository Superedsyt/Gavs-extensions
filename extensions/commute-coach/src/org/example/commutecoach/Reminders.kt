package org.example.commutecoach

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.Icon
import kav.kavapp.api.Kav
import org.json.JSONArray
import java.util.Calendar

/** A routine that is coming up: the place, the usual time (ms) and a key for "this place, this day". */
class Up(val cluster: Cluster, val atMs: Long, val key: String)

/**
 * A notification a few minutes before a routine trip. One Android alarm ("remind") is always set for the next routine:
 * when it rings, the trip is planned with live times and the notification says when to leave. A routine is told once
 * per day, and nothing is sent when you are already at the place.
 */
class Reminders(private val kav: Kav, private val coach: Coach, private val views: Views, private val l: L) {
    private val prefs = kav.context().getSharedPreferences("commute_sent", Context.MODE_PRIVATE)

    private fun sent(): MutableList<String> {
        val out = ArrayList<String>()
        try {
            val arr = JSONArray(prefs.getString("keys", null) ?: "[]")
            for (i in 0 until arr.length()) out.add(arr.optString(i))
        } catch (e: Exception) {
        }
        return out
    }

    private fun markSent(key: String) {
        val keys = sent()
        keys.add(key)
        val arr = JSONArray()
        for (k in keys.takeLast(30)) arr.put(k)
        prefs.edit().putString("keys", arr.toString()).apply()
    }

    private fun leadMs(): Long = coach.settings().optInt("lead", 15) * 60_000L

    /** Every routine whose reminder time is after [afterMs], for today and the next two days, soonest first. */
    private fun upcoming(afterMs: Long): List<Up> {
        val s = coach.settings()
        val minTrips = s.optInt("min_trips", 3)
        val window = s.optInt("window", 75)
        val lead = leadMs()
        val nowMs = System.currentTimeMillis()
        val all = clusters(coach.history.all())
        val out = ArrayList<Up>()
        for (d in 0..2) {
            val day = Calendar.getInstance().apply {
                timeInMillis = nowMs
                add(Calendar.DAY_OF_YEAR, d)
            }
            val bucket = bucketOf(day)
            for (c in all) {
                for (m in usualTimes(c, bucket, nowMs)) {
                    val cal = (day.clone() as Calendar).apply {
                        set(Calendar.HOUR_OF_DAY, m / 60)
                        set(Calendar.MINUTE, m % 60)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    val at = cal.timeInMillis
                    if (at - lead <= afterMs) continue
                    if (score(c, at, nowMs, window) < minTrips * 0.7) continue
                    val stamp = cal.get(Calendar.YEAR) * 10000 + (cal.get(Calendar.MONTH) + 1) * 100 + cal.get(Calendar.DAY_OF_MONTH)
                    out.add(Up(c, at, "${(c.lat * 10000).toLong()}|${(c.lon * 10000).toLong()}|$stamp|$m"))
                }
            }
        }
        return out.sortedBy { it.atMs }
    }

    /** Sets the one alarm for the next routine that hasn't been told yet, or takes it out. */
    fun scheduleNext() {
        if (!coach.settings().optBoolean("notify", true)) {
            kav.alarm("remind", 0)
            return
        }
        val done = sent()
        val next = upcoming(System.currentTimeMillis()).firstOrNull { it.key !in done }
        if (next == null) kav.alarm("remind", 0) else kav.alarm("remind", next.atMs - leadMs())
    }

    /** The alarm rang (or Kav started): tell the routine that is due, then set the alarm for the next one. */
    fun onRemind() {
        val s = coach.settings()
        if (!s.optBoolean("notify", true)) {
            scheduleNext()
            return
        }
        coach.sync()
        val now = System.currentTimeMillis()
        val lead = leadMs()
        val done = sent()
        val due = upcoming(now - 20 * 60_000L).firstOrNull { it.atMs - lead <= now + 10 * 60_000L && it.key !in done }
        if (due != null) {
            val loc = if (s.optBoolean("location", true)) Locator.last(kav.context()) else null
            val c = due.cluster
            if (loc != null && metres(loc.lat, loc.lon, c.lat, c.lon) <= 400) {
                markSent(due.key)
            } else {
                val r = coach.planFor(c, loc)
                when (r.state) {
                    State.OK -> {
                        post(r, due)
                        markSent(due.key)
                    }
                    State.ERROR -> {
                        // The planner didn't answer: try again in 5 minutes, while the reminder is still current.
                        kav.alarm("remind", now + 5 * 60_000L)
                        return
                    }
                    else -> kav.log("no reminder: ${r.state}")
                }
            }
        }
        scheduleNext()
    }

    private fun post(r: Result, u: Up) {
        val ctx = kav.context()
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.areNotificationsEnabled()) {
            kav.log("notifications are off for Kav in Android's settings")
            return
        }
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, l.t("Usual trips", "נסיעות קבועות"), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val name = u.cluster.name.ifEmpty { l.t("your usual place", "המקום הקבוע") }
        val text = views.summary(r)
        val open = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val builder = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(icon())
            .setContentTitle(l.t("Usual trip to $name", "נסיעה קבועה ל$name"))
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(45 * 60_000L)
        if (open != null) {
            builder.setContentIntent(PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
        nm.notify(NOTIFICATION_BASE + (u.key.hashCode() and 0xFFFF), builder.build())
    }

    /** A white clock on nothing: Android reads only the shape of a status-bar icon. */
    private fun icon(): Icon {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 9f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawCircle(48f, 48f, 38f, paint)
        canvas.drawLine(48f, 48f, 48f, 24f, paint)
        canvas.drawLine(48f, 48f, 66f, 58f, paint)
        return Icon.createWithBitmap(bmp)
    }

    companion object {
        private const val CHANNEL = "commute_coach_usual"
        private const val NOTIFICATION_BASE = 7300
    }
}
