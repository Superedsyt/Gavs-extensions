package org.example.tripcal

import org.json.JSONObject
import java.util.Locale

class L(val hebrew: Boolean) {
    val locale: Locale = if (hebrew) Locale("he") else Locale.ENGLISH
    fun t(en: String, he: String): String = if (hebrew) he else en
    val arrow: String get() = if (hebrew) "←" else "→"
}

fun JSONObject.str(key: String): String = if (isNull(key)) "" else optString(key)
