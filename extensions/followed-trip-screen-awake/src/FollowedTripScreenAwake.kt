package org.gav.extensions.screenawake

import android.os.Handler
import android.os.Looper
import android.view.View
import org.json.JSONObject
import kav.kavapp.api.Kav
import kav.kavapp.api.KavExtension

/**
 * Uses a transparent Kav screen overlay View's keepScreenOn property.
 *
 * Android only honours this while Kav's Activity/window is visible. It does
 * not use a background wake lock and cannot keep the display lit outside Kav.
 */
class FollowedTripScreenAwake : KavExtension {
    private lateinit var kav: Kav
    private val main = Handler(Looper.getMainLooper())

    @Volatile private var enabled = true
    @Volatile private var mode = "ride"
    @Volatile private var maxMinutes = 120
    @Volatile private var tripActive = false
    @Volatile private var currentStepKind = ""
    @Volatile private var deadlineMillis = 0L

    @Volatile private var keepAwakeView: View? = null
    private var timeoutTask: Runnable? = null

    override fun start(kav: Kav) {
        this.kav = kav
        readSettings(kav.settings())

        // A transparent, touch-through view keeps the Activity's screen awake
        // only while it is attached and the followed-trip conditions are met.
        kav.part("screen.overlay", "after") { context, _ ->
            View(context).apply {
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                isClickable = false
                isFocusable = false
                keepAwakeView = this
                refreshKeepScreenOn()
            }
        }

        kav.onSettings { all ->
            readSettings(all)
            main.post { refreshKeepScreenOn() }
        }

        kav.onTrip { raw ->
            try {
                val event = JSONObject(raw)
                when (event.optString("event")) {
                    "start" -> {
                        tripActive = true
                        currentStepKind = event.optJSONObject("step")?.optString("kind", "") ?: ""
                        deadlineMillis = System.currentTimeMillis() + maxMinutes * 60_000L
                        scheduleTimeout()
                    }
                    "step", "replan" -> {
                        tripActive = true
                        currentStepKind = event.optJSONObject("step")?.optString("kind", "") ?: currentStepKind
                    }
                    "end" -> {
                        tripActive = false
                        currentStepKind = ""
                        deadlineMillis = 0L
                        cancelTimeout()
                    }
                    // "shown", "eta" and "alight" do not change the actual trip step.
                }
                main.post { refreshKeepScreenOn() }
            } catch (t: Throwable) {
                kav.log("Screen Awake: couldn't read followed-trip event: ${t.message}")
            }
        }

        kav.log("Followed Trip Screen Awake started")
    }

    private fun readSettings(raw: String) {
        try {
            val s = JSONObject(raw)
            enabled = s.optBoolean("enabled", true)
            mode = s.optString("mode", "ride")
            maxMinutes = s.optInt("limit", 120).coerceIn(15, 180)
            if (tripActive && deadlineMillis > 0L) {
                // A settings change adjusts the remaining safety window from now.
                deadlineMillis = System.currentTimeMillis() + maxMinutes * 60_000L
                scheduleTimeout()
            }
        } catch (_: Throwable) {
            enabled = true
            mode = "ride"
            maxMinutes = 120
        }
    }

    private fun shouldKeepScreenOn(): Boolean {
        if (!enabled || !tripActive) return false
        if (deadlineMillis > 0L && System.currentTimeMillis() >= deadlineMillis) return false
        return mode == "all" || currentStepKind == "ride"
    }

    private fun refreshKeepScreenOn() {
        val active = shouldKeepScreenOn()
        keepAwakeView?.keepScreenOn = active
        if (tripActive && deadlineMillis > 0L && System.currentTimeMillis() >= deadlineMillis) {
            tripActive = false
            currentStepKind = ""
            cancelTimeout()
            keepAwakeView?.keepScreenOn = false
            kav.log("Screen Awake safety limit reached; screen-on request released")
        }
    }

    private fun scheduleTimeout() {
        cancelTimeout()
        val delay = (deadlineMillis - System.currentTimeMillis()).coerceAtLeast(1L)
        val task = Runnable {
            tripActive = false
            currentStepKind = ""
            deadlineMillis = 0L
            keepAwakeView?.keepScreenOn = false
            kav.log("Screen Awake safety timer expired")
        }
        timeoutTask = task
        main.postDelayed(task, delay)
        main.post { refreshKeepScreenOn() }
    }

    private fun cancelTimeout() {
        timeoutTask?.let { main.removeCallbacks(it) }
        timeoutTask = null
    }
}
