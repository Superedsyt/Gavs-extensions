package org.example.kavseasonal

import android.content.Context
import android.icu.util.HebrewCalendar
import android.icu.util.Calendar as IcuCalendar
import android.icu.util.TimeZone as IcuTimeZone
import android.os.Handler
import android.os.Looper
import kav.kavapp.api.Kav
import kav.kavapp.api.KavExtension
import java.io.File
import java.util.Calendar
import java.util.TimeZone

/** Automatically selects the installed Jewish-holiday theme in Kav. */
class SeasonalController : KavExtension {
    private lateinit var kav: Kav
    private val handler = Handler(Looper.getMainLooper())
    // A sentinel ensures the first run also restores the baseline outside a holiday.
    private var lastSelection: String? = "__not_checked_yet__"

    private val checkRunnable = object : Runnable {
        override fun run() {
            try {
                val now = System.currentTimeMillis()
                val selection = HolidayCalendar.themeAt(now)
                if (selection != lastSelection) {
                    kav.log("Seasonal check: desired theme = ${selection ?: "(baseline / no holiday)"}")
                    if (ThemeBridge.apply(kav, selection)) {
                        lastSelection = selection
                        kav.log("Seasonal theme applied: ${selection ?: "restored original theme"}")
                    } else {
                        kav.log("Seasonal theme was not applied; see ThemeBridge diagnostics above")
                    }
                }
            } catch (t: Throwable) {
                kav.log("Seasonal controller error: ${t.javaClass.simpleName}: ${t.message}")
            }
            handler.postDelayed(this, CHECK_INTERVAL_MS)
        }
    }

    override fun start(kav: Kav) {
        this.kav = kav
        if (kav.apiVersion() < 5) {
            kav.log("Jewish Holiday Theme Controller requires Kav API 5 / Kav 5.2+")
            return
        }
        handler.removeCallbacks(checkRunnable)
        handler.post(checkRunnable)

        // API 5 alarms also run the check after Kav has been closed/swiped away.
        kav.onAlarm { id ->
            if (id == ALARM_ID) {
                handler.post {
                    checkRunnable.run()
                    scheduleNextSunsetAlarm()
                }
            }
        }
        scheduleNextSunsetAlarm()
    }

    private fun scheduleNextSunsetAlarm() {
        try {
            val now = System.currentTimeMillis()
            val next = HolidayCalendar.nextSunsetAfter(now) + ALARM_GRACE_MS
            kav.alarm(ALARM_ID, next)
        } catch (t: Throwable) {
            kav.log("Could not schedule next holiday boundary: ${t.message}")
        }
    }

    companion object {
        private const val CHECK_INTERVAL_MS = 15 * 60 * 1000L
        private const val ALARM_ID = "jewish-holiday-theme"
        private const val ALARM_GRACE_MS = 2 * 60 * 1000L
    }
}

/** Hebrew-calendar dates in Israel. The selected date changes at local sunset. */
internal object HolidayCalendar {
    private val israelIcu = IcuTimeZone.getTimeZone("Asia/Jerusalem")
    private val israelJava = TimeZone.getTimeZone("Asia/Jerusalem")
    private const val LAT = 32.0853
    private const val LON = 34.7818

    fun themeAt(epochMillis: Long): String? {
        val local = Calendar.getInstance(israelJava).apply { timeInMillis = epochMillis }
        val effective = if (epochMillis >= sunsetMillis(local)) {
            (local.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
        } else local

        val hebrew = HebrewCalendar(israelIcu).apply { timeInMillis = effective.timeInMillis }
        val day = hebrew.get(IcuCalendar.DAY_OF_MONTH)
        val month = hebrew.get(IcuCalendar.MONTH)
        val leapYear = hebrew.getActualMaximum(IcuCalendar.MONTH) >= 12

        // ICU represents Adar II in leap years and Adar in common years as ADAR.
        // ADAR_1 is a separate month and is deliberately not used for Purim.
        return when {
            month == HebrewCalendar.SHEVAT && day == 15 -> "season-tu-bishvat"
            month == HebrewCalendar.ADAR && day == 14 -> "season-purim"
            month == HebrewCalendar.IYAR && day == 5 -> "season-independence-day"
            month == HebrewCalendar.TISHRI && day in 1..2 -> "season-rosh-hashanah"
            month == HebrewCalendar.TISHRI && day in 15..21 -> "season-sukkot"
            month == HebrewCalendar.KISLEV && day >= 25 -> "season-hanukkah"
            month == HebrewCalendar.TEVET && day <= if (kislevHas30Days(hebrew)) 3 else 2 -> "season-hanukkah"
            else -> null
        }
    }

    fun nextSunsetAfter(epochMillis: Long): Long {
        val today = Calendar.getInstance(israelJava).apply { timeInMillis = epochMillis }
        val sunset = sunsetMillis(today)
        if (epochMillis < sunset) return sunset
        val tomorrow = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
        return sunsetMillis(tomorrow)
    }

    private fun kislevHas30Days(calendar: HebrewCalendar): Boolean {
        val copy = calendar.clone() as HebrewCalendar
        copy.set(IcuCalendar.MONTH, HebrewCalendar.KISLEV)
        copy.set(IcuCalendar.DAY_OF_MONTH, 1)
        return copy.getActualMaximum(IcuCalendar.DAY_OF_MONTH) == 30
    }

    /** NOAA-style sunset approximation for central Israel; not intended for religious timing. */
    private fun sunsetMillis(day: Calendar): Long {
        val n = day.get(Calendar.DAY_OF_YEAR)
        val longitudeHour = LON / 15.0
        val t = n + ((18.0 - longitudeHour) / 24.0)
        val meanAnomaly = 0.9856 * t - 3.289
        var trueLongitude = meanAnomaly + 1.916 * sinDeg(meanAnomaly) +
            0.020 * sinDeg(2 * meanAnomaly) + 282.634
        trueLongitude = ((trueLongitude % 360.0) + 360.0) % 360.0
        var rightAscension = Math.toDegrees(kotlin.math.atan(
            0.91764 * kotlin.math.tan(Math.toRadians(trueLongitude))
        ))
        rightAscension = ((rightAscension % 360.0) + 360.0) % 360.0
        rightAscension += kotlin.math.floor(trueLongitude / 90.0) * 90.0 -
            kotlin.math.floor(rightAscension / 90.0) * 90.0
        rightAscension /= 15.0

        val sinDeclination = 0.39782 * sinDeg(trueLongitude)
        val cosDeclination = kotlin.math.cos(kotlin.math.asin(sinDeclination))
        val cosHourAngle = (kotlin.math.cos(Math.toRadians(90.833)) -
            sinDeclination * kotlin.math.sin(Math.toRadians(LAT))) /
            (cosDeclination * kotlin.math.cos(Math.toRadians(LAT)))

        if (cosHourAngle !in -1.0..1.0) {
            return (day.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, 18)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        val hourAngleDegrees = Math.toDegrees(kotlin.math.acos(cosHourAngle))
        val localMeanTime = hourAngleDegrees / 15.0 + rightAscension - 0.06571 * t - 6.622
        val utcHour = ((localMeanTime - longitudeHour) % 24.0 + 24.0) % 24.0
        val utcMidnight = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
        }.timeInMillis
        return utcMidnight + (utcHour * 3_600_000.0).toLong()
    }

    private fun sinDeg(value: Double) = kotlin.math.sin(Math.toRadians(value))
}

/**
 * Kav 5.2.x adapter, using the app's own live Hub/Registry and screen-selection path.
 * Internal names are intentionally isolated here because they are not part of Kav's public API.
 */
internal object ThemeBridge {
    private const val PREFS = "kav-seasonal-controller"
    private const val BASELINE_CAPTURED = "baselineCaptured"
    private const val BASELINE_NONE = "baselineNone"
    private const val BASELINE_IDENTITY = "baselineIdentity"

    fun apply(kav: Kav, themeName: String?): Boolean {
        val context = kav.context().applicationContext
        val loader = kav.kavClassLoader()
        val dir = File(context.filesDir, "ext")

        // Reuse Kav's already-open Hub. Constructing a second Registry would run its cleanup routine
        // concurrently with Kav's installer, so this deliberately never creates a Registry itself.
        val extAppClass = loader.loadClass("uk.noammm.kav.ext.ExtApp")
        val extApp = extAppClass.getField("INSTANCE").get(null)
        val hub = extAppClass.getMethod("hub", Context::class.java).invoke(extApp, context)
        val registry = hub.javaClass.getMethod("getRegistry").invoke(hub)
        val installedClass = loader.loadClass("uk.noammm.kav.ext.Registry\$Installed")
        val installed = registry.javaClass.getMethod("getInstalled").invoke(registry) as? List<*>
            ?: run {
                kav.log("Seasonal diagnostic: Registry.getInstalled() did not return a List")
                return false
            }
        kav.log("Seasonal diagnostic: registry contains ${installed.size} installed extension(s)")

        val screensClass = loader.loadClass("uk.noammm.kav.ext.Screens")
        val screens = screensClass.getField("INSTANCE").get(null)
        val themeClass = loader.loadClass("uk.noammm.kav.ext.Screens\$Theme")
        val currentTheme = screensClass.getMethod("getTheme").invoke(screens)

        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        captureBaselineOnce(prefs, currentTheme)

        val targetTheme: Any? = if (themeName == null) {
            restoreBaseline(prefs, registry, installedClass, screensClass, screens)
        } else {
            // Locate the theme even when it is disabled. Kav 5.2.5 exposes the
            // supported enable operation on Hub, not on Registry$Installed.
            val candidate = installed.firstOrNull { item ->
                if (item == null) return@firstOrNull false
                val identity = item.javaClass.getMethod("getIdentity").invoke(item) as? String ?: ""
                val name = identity.substringAfterLast('/')
                val problem = item.javaClass.getMethod("getProblem").invoke(item) as? String ?: ""
                val manifest = item.javaClass.getMethod("getManifest").invoke(item)
                val isTheme = manifest.javaClass.getMethod("isTheme").invoke(manifest) as? Boolean ?: false
                val matches = name == themeName || identity == themeName || identity.endsWith("/$themeName")
                kav.log("Seasonal diagnostic: installed identity='$identity', name='$name', problem='$problem', isTheme=$isTheme")
                matches && problem.isEmpty() && isTheme
            } ?: run {
                kav.log("Seasonal diagnostic: no healthy theme matched ID '$themeName'")
                return false
            }

            val candidateIdentity = candidate.javaClass.getMethod("getIdentity").invoke(candidate) as String
            val candidateEnabled = candidate.javaClass.getMethod("getEnabled").invoke(candidate) as Boolean
            if (!candidateEnabled) {
                kav.log("Seasonal diagnostic: enabling theme '$candidateIdentity' through Hub.setEnabled()")
                hub.javaClass.getMethod(
                    "setEnabled",
                    String::class.java,
                    java.lang.Boolean.TYPE
                ).invoke(hub, candidateIdentity, true)
            }

            // Re-read the registry after Hub.setEnabled() because the original Installed
            // value is immutable and still contains the old enabled flag.
            val refreshed = registry.javaClass.getMethod("getInstalled").invoke(registry) as? List<*>
                ?: run {
                    kav.log("Seasonal diagnostic: could not refresh installed extensions after enabling")
                    return false
                }
            val enabledTheme = refreshed.firstOrNull { item ->
                if (item == null) return@firstOrNull false
                val identity = item.javaClass.getMethod("getIdentity").invoke(item) as? String ?: ""
                val enabled = item.javaClass.getMethod("getEnabled").invoke(item) as? Boolean ?: false
                identity == candidateIdentity && enabled
            } ?: run {
                kav.log("Seasonal diagnostic: Hub.setEnabled() returned, but '$candidateIdentity' is still disabled")
                return false
            }

            screensClass.getMethod("themeOf", installedClass).invoke(screens, enabledTheme)
                ?: run {
                    kav.log("Seasonal diagnostic: Screens.themeOf() returned null for '$themeName'")
                    return false
                }
        }

        if (themeName != null && targetTheme == null) {
            kav.log("Seasonal diagnostic: target theme resolved to null for '$themeName'")
            return false
        }
        // Do not short-circuit merely because Screens already reports this theme.
        // Screens is the persisted selection; ExtLook is the live Compose theme state.
        // They can disagree after startup or a previous partial publication, so always
        // push the selected theme through the live setter at least once per selection.

        // Screens.chooseTheme persists the resolved theme. ExtShown.publish then applies it through
        // ExtLook.set on Kav's main thread, exactly as Kav does for its own Settings UI.
        kav.log("Seasonal diagnostic: persisting theme; extension directory='${dir.absolutePath}'")
        screensClass.getMethod("chooseTheme", File::class.java, themeClass)
            .invoke(screens, dir, targetTheme)
        val shownClass = loader.loadClass("uk.noammm.kav.ui.ExtShown")
        val shown = shownClass.getField("INSTANCE").get(null)
        shownClass.getMethod("publish").invoke(shown)

        // ExtShown.publish() normally forwards Screens.getTheme() to ExtLook, but
        // force the live theme state through Kav's actual setter as a second step.
        val lookClass = loader.loadClass("uk.noammm.kav.ui.ExtLook")
        val look = lookClass.getField("INSTANCE").get(null)
        lookClass.getMethod("set\$app_release", themeClass).invoke(look, targetTheme)
        val liveTheme = lookClass.getDeclaredField("theme").let { field ->
            field.isAccessible = true
            field.get(look)
        }
        if (liveTheme == null) {
            throw IllegalStateException("Kav ExtLook did not retain the selected theme")
        }
        val appliedIdentity = runCatching {
            liveTheme.javaClass.getMethod("getIdentity").invoke(liveTheme)
        }.getOrNull()
        kav.log("Seasonal diagnostic: live ExtLook theme identity='$appliedIdentity'")
        return true
    }

    private fun captureBaselineOnce(prefs: android.content.SharedPreferences, currentTheme: Any?) {
        if (prefs.getBoolean(BASELINE_CAPTURED, false)) return
        val editor = prefs.edit().putBoolean(BASELINE_CAPTURED, true)
        if (currentTheme == null) {
            editor.putBoolean(BASELINE_NONE, true)
        } else {
            val identity = currentTheme.javaClass.getMethod("getIdentity").invoke(currentTheme) as String
            editor.putBoolean(BASELINE_NONE, false).putString(BASELINE_IDENTITY, identity)
        }
        editor.commit()
    }

    private fun restoreBaseline(
        prefs: android.content.SharedPreferences,
        registry: Any,
        installedClass: Class<*>,
        screensClass: Class<*>,
        screens: Any,
    ): Any? {
        if (prefs.getBoolean(BASELINE_NONE, true)) return null
        val identity = prefs.getString(BASELINE_IDENTITY, null) ?: return null
        val item = registry.javaClass.getMethod("get", String::class.java).invoke(registry, identity)
            ?: return null
        return screensClass.getMethod("themeOf", installedClass).invoke(screens, item)
    }
}
