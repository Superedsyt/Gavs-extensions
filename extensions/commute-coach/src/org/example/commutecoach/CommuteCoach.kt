package org.example.commutecoach

import kav.kavapp.api.Kav
import kav.kavapp.api.KavExtension

class CommuteCoach : KavExtension {
    override fun start(kav: Kav) {
        val l = L(kav.locale() == "he")
        val coach = Coach(kav)
        val views = Views(kav, coach, l)

        kav.card("home") { context, _ -> views.homeCard(context) }
        kav.screen("usual") { context, _ -> views.usualView(context) }

        // Kav's Recent trips list is short: copy it into our own history now and every few hours.
        val threeHours = 3 * 60 * 60_000L
        kav.onAlarm { id ->
            if (id == "sync") {
                coach.background {
                    coach.sync()
                    kav.alarm("sync", System.currentTimeMillis() + threeHours)
                }
            }
        }
        coach.background { coach.sync() }
        kav.alarm("sync", System.currentTimeMillis() + threeHours)

        kav.log("Commute Coach started")
    }
}
