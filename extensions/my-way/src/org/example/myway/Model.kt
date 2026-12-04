package org.example.myway

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class Place(val name: String, val lat: Double, val lon: Double) {
    fun toJson(): JSONObject = JSONObject().put("name", name).put("lat", lat).put("lon", lon)

    companion object {
        fun from(o: JSONObject?): Place? {
            if (o == null || o.isNull("lat") || o.isNull("lon")) return null
            return Place(o.str("name"), o.optDouble("lat"), o.optDouble("lon"))
        }
    }
}

/**
 * One rule. [from] and [to] pick the trips it is about (empty: any); [changeAt] is a stop or station the route must
 * change at; [lines] are line numbers of which the route must use one. [allowDirect] lets a route with no change pass
 * the change test; [bothWays] makes the rule apply to the way back too.
 */
class Rule(
    var id: String = UUID.randomUUID().toString().substring(0, 8),
    var name: String = "",
    var enabled: Boolean = true,
    var from: Place? = null,
    var to: Place? = null,
    var changeAt: Place? = null,
    var lines: String = "",
    var allowDirect: Boolean = false,
    var bothWays: Boolean = true,
) {
    fun lineList(): List<String> =
        lines.split(',', ';', ' ', '،', '/').map { it.trim() }.filter { it.isNotEmpty() }

    fun autoName(l: L): String = when {
        from != null && to != null -> "${from!!.name} → ${to!!.name}"
        to != null -> l.t("To ${to!!.name}", "אל ${to!!.name}")
        from != null -> l.t("From ${from!!.name}", "מ${from!!.name}")
        else -> l.t("Any trip", "כל נסיעה")
    }

    fun title(l: L): String = name.ifBlank { autoName(l) }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("on", enabled)
        .put("from", from?.toJson() ?: JSONObject.NULL)
        .put("to", to?.toJson() ?: JSONObject.NULL)
        .put("at", changeAt?.toJson() ?: JSONObject.NULL)
        .put("lines", lines).put("direct", allowDirect).put("both", bothWays)

    companion object {
        fun from(o: JSONObject) = Rule(
            id = o.optString("id"),
            name = o.optString("name"),
            enabled = o.optBoolean("on", true),
            from = Place.from(o.optJSONObject("from")),
            to = Place.from(o.optJSONObject("to")),
            changeAt = Place.from(o.optJSONObject("at")),
            lines = o.optString("lines"),
            allowDirect = o.optBoolean("direct", false),
            bothWays = o.optBoolean("both", true),
        )
    }
}

/** The rules, on the phone. [all] is what the route hooks read, so they never wait for storage. */
class Rules(context: Context) {
    private val prefs = context.getSharedPreferences("my_way_rules", Context.MODE_PRIVATE)

    @Volatile
    var all: List<Rule> = load()
        private set

    private fun load(): List<Rule> = try {
        val arr = JSONArray(prefs.getString("rules", null) ?: "[]")
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let { o -> Rule.from(o) } }
    } catch (e: Exception) {
        emptyList()
    }

    @Synchronized
    private fun save(list: List<Rule>) {
        val arr = JSONArray()
        for (r in list) arr.put(r.toJson())
        prefs.edit().putString("rules", arr.toString()).apply()
        all = list
    }

    fun has(id: String) = all.any { it.id == id }

    @Synchronized
    fun upsert(rule: Rule) {
        val copy = Rule.from(rule.toJson())
        save(if (has(rule.id)) all.map { if (it.id == rule.id) copy else it } else all + copy)
    }

    @Synchronized
    fun delete(id: String) = save(all.filter { it.id != id })
}
