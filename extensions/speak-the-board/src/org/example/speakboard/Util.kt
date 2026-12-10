package org.example.speakboard

import org.json.JSONObject
import java.util.Locale

/** English or Hebrew, by Kav's own language. */
class L(private val hebrew: Boolean) {
    val locale: Locale = if (hebrew) Locale("he") else Locale.ENGLISH
    fun t(en: String, he: String): String = if (hebrew) he else en
}

fun JSONObject.str(key: String): String = if (isNull(key)) "" else optString(key)
