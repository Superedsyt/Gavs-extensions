package org.example.rideyearbook

import kav.kavapp.api.Kav
import kav.kavapp.api.KavExtension

class RideYearbook : KavExtension {
    override fun start(kav: Kav) {
        val l = L(kav.locale() == "he")
        val store = Store(kav.context())
        val follower = Follower(store)
        val screens = Screens(kav, store, l)

        // Needs the rider to switch on "Follow your trips" on this extension's page. Told on a thread of Kav's.
        kav.onTrip { event ->
            try {
                follower.onEvent(event)
            } catch (t: Throwable) {
                kav.log("trip event failed: $t")
            }
        }

        kav.card("home") { context, _ ->
            try {
                screens.homeCard(context)
            } catch (t: Throwable) {
                kav.log("card failed: $t")
                null
            }
        }
        kav.screen("yearbook") { context, _ -> screens.page(context) }

        kav.log("Ride Yearbook started")
    }
}
