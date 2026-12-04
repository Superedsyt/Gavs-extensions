package org.example.commutecoach

import android.os.Handler
import android.os.Looper
import kav.kavapp.api.Kav
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

enum class State { NOT_ALLOWED, LEARNING, NO_MATCH, NO_ORIGIN, ERROR, OK }

class Result(
    val state: State,
    val seen: Int = 0,
    val cluster: Cluster? = null,
    val route: JSONObject? = null,
    val origin: Spot? = null,
    val fromGps: Boolean = false,
)

/** The brain: sync the history, pick the routine that fits now, plan it, remember the answer for a minute. */
class Coach(private val kav: Kav) {
    val history = History(kav.context())
    private val main = Handler(Looper.getMainLooper())
    private val pool = Executors.newSingleThreadExecutor { r -> Thread(r, "commute-coach").apply { isDaemon = true } }

    @Volatile var cache: Result? = null
    @Volatile private var cachedAt = 0L

    fun fresh(): Result? {
        val c = cache
        return if (c != null && System.currentTimeMillis() - cachedAt < 45_000) c else null
    }

    fun onMain(block: () -> Unit) {
        main.post {
            try {
                block()
            } catch (t: Throwable) {
                kav.log("ui failed: $t")
            }
        }
    }

    /** Runs work on our own thread. Anything uncaught here would close Kav, so everything is caught. */
    fun background(work: () -> Unit) {
        pool.execute {
            try {
                work()
            } catch (t: Throwable) {
                kav.log("background failed: $t")
            }
        }
    }

    fun settings(): JSONObject = try {
        JSONObject(kav.settings())
    } catch (e: Exception) {
        JSONObject()
    }

    /** Copies kav.trips() into our own history. -1 while the rider hasn't allowed it. */
    fun sync(): Int {
        val json = try {
            kav.trips()
        } catch (e: Exception) {
            null
        }
        return history.merge(json)
    }

    fun refresh(done: (Result) -> Unit) = background {
        val r = compute()
        cache = r
        cachedAt = System.currentTimeMillis()
        done(r)
    }

    private fun compute(): Result {
        if (sync() < 0) return Result(State.NOT_ALLOWED)
        val s = settings()
        val minTrips = s.optInt("min_trips", 3)
        val window = s.optInt("window", 75)
        val useLocation = s.optBoolean("location", true)

        val trips = history.all()
        if (trips.size < minTrips) return Result(State.LEARNING, seen = trips.size)

        val now = System.currentTimeMillis()
        val loc = if (useLocation) Locator.last(kav.context()) else null
        val pick = clusters(trips)
            .map { it to score(it, now, now, window) }
            .filter { it.second >= minTrips * 0.7 }
            .sortedByDescending { it.second }
            .firstOrNull { loc == null || metres(loc.lat, loc.lon, it.first.lat, it.first.lon) > 400 }
            ?.first ?: return Result(State.NO_MATCH, seen = trips.size)

        return planFor(pick, loc)
    }

    /**
     * Plans a trip to one of the places now: from the phone's location when there is one, else from where the rider
     * most often starts. Asks the network, so never on the main thread.
     */
    fun planFor(pick: Cluster, loc: Spot?): Result {
        val origin = loc ?: commonOrigin(pick) ?: return Result(State.NO_ORIGIN, cluster = pick)
        val query = JSONObject()
            .put("from", JSONArray().put(origin.lat).put(origin.lon))
            .put("to", JSONArray().put(pick.lat).put(pick.lon))
            .put("at", 0)
            .put("way", "d")
        val answer = try {
            kav.plan(query.toString())
        } catch (e: Exception) {
            kav.log("plan failed: $e")
            null
        } ?: return Result(State.ERROR, cluster = pick)
        val routes = JSONObject(answer).optJSONArray("routes")
        if (routes == null || routes.length() == 0) return Result(State.ERROR, cluster = pick)
        return Result(State.OK, cluster = pick, route = routes.getJSONObject(0), origin = origin, fromGps = loc != null)
    }
}
