package org.example.tripmusic

class L(private val hebrew: Boolean) {
    fun t(en: String, he: String): String = if (hebrew) he else en
}
