package org.example.farecalc

/** The routes of one search side by side. */
class Search(val ests: List<Est>) {
    val cheapest: Est = ests.minWithOrNull(compareBy<Est>({ it.cost }, { it.arr }))!!
    val fastest: Est = ests.minByOrNull { it.arr }!!
    val allSame: Boolean = ests.all { Math.abs(it.cost - cheapest.cost) < 0.005 }
}

/**
 * A result's card is told only its own route, so the annotator (which is told every route of a search) works the
 * fares out and leaves them here, by each route's signature, for the cards to compare with.
 */
object Compare {
    private val map = object : LinkedHashMap<String, Search>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Search>): Boolean = size > 300
    }

    @Synchronized
    fun put(ests: List<Est>) {
        if (ests.isEmpty()) return
        val s = Search(ests)
        for (e in ests) map[e.sig] = s
    }

    @Synchronized
    fun find(sig: String): Search? = map[sig]
}
