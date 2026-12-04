package org.example.commutecoach

import kav.kavapp.api.Kav
import kav.kavapp.api.KavExtension

class CommuteCoach : KavExtension {
    override fun start(kav: Kav) {
        val l = L(kav.locale() == "he")
        val coach = Coach(kav)
        val views = Views(kav, coach, l)
        val reminders = Reminders(kav, coach, views, l)

        kav.card("home") { context, _ -> views.homeCard(context) }
        kav.screen("usual") { context, _ -> views.usualView(context) }

        // Alarms: "sync" copies Kav's short Recent trips list into our history every few hours; "remind" rings a
        // little before the next routine trip. Set the listener here, before anything else: when an alarm wakes Kav,
        // Kav starts the extension first and then tells it. Work is done in the callback so Kav stays awake for it.
        val threeHours = 3 * 60 * 60_000L
        kav.onAlarm { id ->
            try {
                when (id) {
                    "sync" -> {
                        coach.sync()
                        kav.alarm("sync", System.currentTimeMillis() + threeHours)
                        reminders.scheduleNext()
                    }
                    "remind" -> reminders.onRemind()
                }
            } catch (t: Throwable) {
                kav.log("alarm $id failed: $t")
            }
        }

        // Changing "notify" or "lead" moves or removes the alarm.
        kav.onSettings { _ -> coach.background { reminders.scheduleNext() } }

        coach.background {
            coach.sync()
            reminders.onRemind() // tells a routine that is due right now (Kav just opened), then sets the next alarm
        }
        kav.alarm("sync", System.currentTimeMillis() + threeHours)

        kav.log("Commute Coach started")
    }
}
