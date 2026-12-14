package org.example.tripmusic

import kav.kavapp.api.Kav
import org.json.JSONArray
import org.json.JSONObject

/** The home screen widget: a row for each button; a tap on one is told to [tapped]. */
class MusicWidget(private val kav: Kav, private val control: Control, private val l: L) : Kav.Widget {
    private fun row(call: String, title: String, subtitle: String?, icon: String): JSONObject {
        val r = JSONObject().put("title", title).put("icon", icon).put("action", JSONObject().put("call", call))
        if (subtitle != null) r.put("subtitle", subtitle)
        return r
    }

    override fun content(args: String): String {
        val now = NowPlaying.current
        val playing = if (now != null && now.fresh() && now.hasSong) now.playing else control.isPlaying()
        val rows = JSONArray()
        if (now != null && now.fresh() && now.hasSong) {
            val sub = listOf(now.artist, if (now.playing) "" else l.t("Paused", "מושהה")).filter { it.isNotEmpty() }.joinToString(" · ")
            val pos = now.positionNow()
            rows.put(row("toggle", now.title, sub.ifEmpty { null }, "clock").put("value", mmss(pos) + if (now.durationMs > 0) " / " + mmss(now.durationMs) else ""))
        }
        rows
            .put(row("toggle", if (playing) l.t("Pause", "השהיה") else l.t("Play", "ניגון"), if (playing) l.t("Music is playing", "מוזיקה מתנגנת") else l.t("Nothing playing", "שום דבר לא מתנגן"), "clock"))
            .put(row("next", l.t("Next track", "השיר הבא"), null, "list"))
            .put(row("previous", l.t("Previous track", "השיר הקודם"), null, "back"))
            .put(row("up", l.t("Volume up", "הגברת עוצמה"), null, "plus"))
            .put(row("down", l.t("Volume down", "הנמכת עוצמה"), null, "delete"))
        return JSONObject().put("title", l.t("Trip music", "מוזיקה בנסיעה")).put("rows", rows).put("next", 300).toString()
    }

    override fun tapped(tap: String) {
        when (JSONObject(tap).optString("call")) {
            "toggle" -> control.toggle()
            "next" -> control.next()
            "previous" -> control.previous()
            "up" -> control.volumeUp()
            "down" -> control.volumeDown()
        }
    }
}
