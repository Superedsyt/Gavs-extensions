package org.example.linelog

import kav.kavapp.api.Kav
import kav.kavapp.api.KavExtension

class LineLog : KavExtension {
    override fun start(kav: Kav) {
        val l = L(kav.locale() == "he")
        val store = Store(kav.context())
        val follower = Follower(kav, store, l)
        val screens = Screens(kav, store, l)

        // Needs the rider to allow "Follow your trips" on the extension's page.
        kav.onTrip { event -> follower.onEvent(event) }

        kav.card("home") { context, _ -> screens.homeCard(context) }
        kav.screen("log") { context, _ -> screens.logView(context) }
        kav.settingsScreen { context, _ -> screens.settingsView(context) }

        kav.log("Line Log started")
    }
}
