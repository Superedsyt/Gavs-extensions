package org.example.arrivalping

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
import android.net.Uri
import kav.kavapp.api.Kav
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Listens to the trip the rider follows and, when it gets there (or is a few minutes from it), posts a notification
 * whose buttons open the messages app with the words already written. Nothing is sent: the rider presses send.
 */
class Pinger(private val kav: Kav, private val l: L) {
    private var trip: JSONObject? = null
    private var earlySent = false

    private fun settings(): JSONObject = try { JSONObject(kav.settings()) } catch (e: Exception) { JSONObject() }

    @Synchronized
    fun onEvent(text: String) {
        val e = JSONObject(text)
        e.optJSONObject("trip")?.let { trip = it }
        when (e.optString("event")) {
            "start" -> earlySent = false
            "eta" -> {
                val early = settings().optInt("early", 0)
                val eta = e.optLong("eta")
                val now = System.currentTimeMillis() / 1000
                if (early > 0 && !earlySent && eta > now && eta - now <= early * 60L && wanted()) {
                    earlySent = true
                    val mins = Math.max(1, Math.round((eta - now) / 60.0).toInt())
                    post(l.t("About $mins min from ${place()}", "בערך $mins דק׳ מ${place()}"), words(early = mins))
                }
            }
            "end" -> {
                val arrived = e.optString("reason") == "arrived"
                if (arrived && wanted()) post(l.t("Arrived at ${place()}", "הגעתם ל${place()}"), words(early = 0))
                trip = null
                earlySent = false
            }
        }
    }

    private fun place(): String {
        val legs = trip?.optJSONArray("legs") ?: return l.t("your destination", "היעד")
        return legs.optJSONObject(legs.length() - 1)?.optJSONObject("to")?.str("name")?.ifEmpty { null } ?: l.t("your destination", "היעד")
    }

    /** Does this trip qualify: switched on, long enough, and (when a place is set) ending near it. */
    private fun wanted(): Boolean {
        val s = settings()
        if (!s.optBoolean("notify", true)) return false
        val t = trip ?: return false
        val minutes = (t.optLong("arr") - t.optLong("dep")) / 60
        if (minutes < s.optInt("min_minutes", 5)) return false
        val near = s.optJSONObject("only_near")
        if (near != null && !near.isNull("lat")) {
            val legs = t.optJSONArray("legs") ?: return false
            val end = legs.optJSONObject(legs.length() - 1)?.optJSONObject("to") ?: return false
            if (end.optDouble("lat", 0.0) == 0.0) return false
            if (metres(near.optDouble("lat"), near.optDouble("lon"), end.optDouble("lat"), end.optDouble("lon")) > 500) return false
        }
        return true
    }

    private fun clock(): String {
        val twelve = try { JSONObject(kav.prefs()).optInt("clock", 24) == 12 } catch (e: Exception) { false }
        return SimpleDateFormat(if (twelve) "h:mm a" else "HH:mm", if (l.t("e", "h") == "h") Locale("he") else Locale.ENGLISH).format(Date())
    }

    /** The words to send: the rider's own with {place} and {time} filled in, or a default. */
    private fun words(early: Int): String {
        val own = settings().optString("message", "").trim()
        val place = place()
        if (early > 0) return l.t("I'm about $early min from $place.", "אני בערך $early דק׳ מ$place.")
        val template = own.ifEmpty { l.t("I've arrived at {place} ({time}).", "הגעתי ל{place} ({time}).") }
        return template.replace("{place}", place).replace("{time}", clock())
    }

    private fun post(title: String, message: String) {
        val ctx = kav.context()
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.areNotificationsEnabled()) {
            kav.log("notifications are off for Kav in Android's settings")
            return
        }
        nm.createNotificationChannel(NotificationChannel(CHANNEL, l.t("Arrival", "הגעה"), NotificationManager.IMPORTANCE_DEFAULT))
        val icon = icon()
        val s = settings()
        val builder = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(icon)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(Notification.BigTextStyle().bigText(message))
            .setCategory(Notification.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setTimeoutAfter(30 * 60_000L)

        var request = 100
        for (n in 1..2) {
            val name = s.optString("contact${n}_name").trim()
            val phone = s.optString("contact${n}_phone").trim()
            if (phone.isEmpty()) continue
            val sms = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(phone))).apply {
                putExtra("sms_body", message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val pi = PendingIntent.getActivity(ctx, request++, sms, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            builder.addAction(Notification.Action.Builder(icon, l.t("Text ${name.ifEmpty { phone }}", "הודעה ל${name.ifEmpty { phone }}"), pi).build())
        }
        val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, message) }
        val chooser = Intent.createChooser(send, null).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        val share = PendingIntent.getActivity(ctx, request, chooser, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        builder.addAction(Notification.Action.Builder(icon, l.t("Share…", "שיתוף…"), share).build())

        nm.notify(NOTIFICATION_ID, builder.build())
    }

    /** A white pin on nothing: Android reads only the shape of a status-bar icon. */
    private fun icon(): Icon {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 10f }
        c.drawCircle(48f, 40f, 24f, p)
        c.drawLine(48f, 64f, 48f, 84f, p)
        p.style = Paint.Style.FILL
        c.drawCircle(48f, 40f, 8f, p)
        return Icon.createWithBitmap(bmp)
    }

    companion object {
        private const val CHANNEL = "arrival_ping"
        private const val NOTIFICATION_ID = 7500
    }
}
