package org.example.farecalc

import kav.kavapp.api.Kav
import kav.kavapp.api.KavExtension
import org.json.JSONArray
import org.json.JSONObject

class FareCalc : KavExtension {
    override fun start(kav: Kav) {
        val l = L(kav.locale() == "he")
        val line = ResultsLine(kav, l)

        // The line under each result. Null (no ride, nothing to price) takes no room.
        kav.card("results") { context, about ->
            try {
                line.create(context, about)
            } catch (t: Throwable) {
                kav.log("results line failed: $t")
                null
            }
        }

        // The annotator is told every route of a search at once: it works out all the fares, leaves them for the cards
        // to compare with, and tags the cheapest route.
        kav.provide("results.annotate") { input ->
            val routes = JSONObject(input).getJSONArray("routes")
            val prices = Prices.read(kav)
            val ests = arrayOfNulls<Est>(routes.length())
            for (i in 0 until routes.length()) ests[i] = FareMath.estimate(routes.getJSONObject(i), prices)
            val priced = ests.filterNotNull()
            Compare.put(priced)

            val out = JSONArray()
            val search = priced.firstOrNull()?.let { Compare.find(it.sig) }
            for (e in ests) {
                val tags = JSONArray()
                if (e != null && search != null && priced.size >= 2 && !search.allSame && e.cost <= search.cheapest.cost + 0.005) {
                    tags.put("cheapest")
                }
                out.put(tags)
            }
            out.toString()
        }

        kav.log("Fare Calculator started")
    }
}
