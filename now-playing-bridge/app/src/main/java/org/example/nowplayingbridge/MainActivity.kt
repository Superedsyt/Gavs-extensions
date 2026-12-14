package org.example.nowplayingbridge

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings as AndroidSettings
import android.text.format.DateUtils
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** The one screen: turn on notification access, say which app is Kav, copy the pairing code, and see what is being sent. */
class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var settings: Settings
    private lateinit var access: TextView
    private lateinit var kav: TextView
    private lateinit var code: TextView
    private lateinit var now: TextView

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1000)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun text(size: Float, bold: Boolean = false, top: Int = 12): TextView = TextView(this).apply {
        textSize = size
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, dp(top), 0, 0)
    }

    private fun button(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { onClick() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
        }
        col.addView(text(24f, true, 0).apply { text = "Now Playing Bridge" })
        col.addView(text(14f).apply {
            text = "Reads what your music app is playing (the song, the artist and where in it you are) and sends it to the Kav app on this phone, for a Kav extension to show. Nothing leaves the phone."
        })

        col.addView(text(16f, true, 24).apply { text = "1. Notification access" })
        access = text(14f, false, 4)
        col.addView(access)
        col.addView(text(12f, false, 2).apply { text = "Android lets an app read what others are playing only this way. This app does not read your notifications." })
        col.addView(button("Open notification access settings") { startActivity(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) })

        col.addView(text(16f, true, 24).apply { text = "2. The Kav app" })
        kav = text(14f, false, 4)
        col.addView(kav)
        col.addView(button("Choose the Kav app") { chooseKav() })

        col.addView(text(16f, true, 24).apply { text = "3. Pairing code" })
        col.addView(text(12f, false, 2).apply { text = "Type this in the extension's settings (Trip Music, Pairing code). It makes sure only this app can talk to it." })
        code = text(30f, true, 8).apply { letterSpacing = 0.15f }
        col.addView(code)
        col.addView(button("Copy the code") {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("pairing code", settings.token))
            Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
        })
        col.addView(button("Make a new code") { settings.newToken(); refresh() })

        col.addView(CheckBox(this).apply {
            text = "Send the cover picture too"
            isChecked = settings.sendArt
            setOnCheckedChangeListener { _, on -> settings.sendArt = on }
        })

        col.addView(text(16f, true, 24).apply { text = "What it is sending" })
        now = text(14f, false, 4)
        col.addView(now)
        col.addView(button("Send what's playing now") { Bridge.send(this, Bridge.last) })
        col.addView(text(12f, false, 12).apply { text = "Test the buttons from here, without Kav:" })
        col.addView(button("Play / pause") { NowPlayingListener.instance?.command("toggle") ?: Toast.makeText(this, "Notification access is off", Toast.LENGTH_LONG).show() })
        col.addView(button("Next") { NowPlayingListener.instance?.command("next") })
        col.addView(button("Previous") { NowPlayingListener.instance?.command("previous") })

        setContentView(ScrollView(this).apply { addView(col, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)) })
    }

    override fun onResume() {
        super.onResume()
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }

    private fun accessOn(): Boolean {
        val enabled = AndroidSettings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return enabled.split(":").any { it.startsWith("$packageName/") }
    }

    private fun refresh() {
        access.text = if (accessOn()) "On." else "Off. Turn on Now Playing Bridge in the list."
        val pkg = settings.kavPackage
        kav.text = if (pkg.isEmpty()) "Not chosen yet." else "${label(pkg)} ($pkg)"
        code.text = settings.token
        val s = Bridge.last
        val sent = if (Bridge.lastSentAt > 0) "Last sent " + DateUtils.getRelativeTimeSpanString(Bridge.lastSentAt, System.currentTimeMillis(), DateUtils.SECOND_IN_MILLIS) else "Nothing sent yet."
        val song = if (s.title.isEmpty()) "Nothing playing." else "${s.title}${if (s.artist.isNotEmpty()) " — ${s.artist}" else ""} (${stateName(s.state)}, ${mmss(s.positionMs)} / ${if (s.durationMs > 0) mmss(s.durationMs) else "?"}) in ${label(s.pkg)}"
        now.text = song + "\n" + sent + if (Bridge.lastError.isNotEmpty()) "\nProblem: ${Bridge.lastError}" else ""
    }

    private fun mmss(ms: Long): String {
        val s = Math.max(0, ms / 1000)
        return "%d:%02d".format(s / 60, s % 60)
    }

    private fun stateName(st: Int) = when (st) { 3 -> "playing"; 2 -> "paused"; 1 -> "stopped"; 6 -> "buffering"; else -> "idle" }

    private fun label(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg
    }

    /** The apps that have a launcher icon, to pick Kav from (the pick is kept; the first time, a likely one is offered). */
    private fun chooseKav() {
        val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(launch, 0)
            .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
            .distinct().filter { it.first != packageName }
            .sortedWith(compareByDescending<Pair<String, String>> { it.second.contains("kav", true) || it.first.contains("kav", true) }.thenBy { it.second.lowercase() })
        if (apps.isEmpty()) {
            Toast.makeText(this, "No apps found", Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Which app is Kav?")
            .setItems(apps.map { "${it.second}  (${it.first})" }.toTypedArray()) { _, i ->
                settings.kavPackage = apps[i].first
                refresh()
            }
            .show()
    }
}
