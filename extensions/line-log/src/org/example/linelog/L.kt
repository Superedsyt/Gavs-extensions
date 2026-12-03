package org.example.linelog

/** English or Hebrew, by Kav's own language. */
class L(private val hebrew: Boolean) {
    fun t(en: String, he: String): String = if (hebrew) he else en
}
