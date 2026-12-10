package org.example.arrivalping

import kav.kavapp.api.Kav
import kav.kavapp.api.KavExtension

class ArrivalPing : KavExtension {
    override fun start(kav: Kav) {
        val pinger = Pinger(kav, L(kav.locale() == "he"))
        // Needs the rider to switch on "Follow your trips" on this extension's page. Told on a thread of Kav's.
        kav.onTrip { event ->
            try {
                pinger.onEvent(event)
            } catch (t: Throwable) {
                kav.log("trip event failed: $t")
            }
        }
        kav.log("Arrival Ping started")
    }
}
