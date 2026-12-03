package org.example.commutecoach

import org.json.JSONObject

/** English or Hebrew, by Kav's own language. */
class L(private val hebrew: Boolean) {
    fun t(en: String, he: String): String = if (hebrew) he else en
}

/** A text field that may be missing or JSON null. */
fun JSONObject.str(key: String): String = if (isNull(key)) "" else optString(key)
