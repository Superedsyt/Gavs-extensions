package org.example.nowplayingbridge

import android.content.Context
import java.security.SecureRandom

/** What you set once: which app is Kav, the pairing code, and whether to send the cover picture. Kept on this phone. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("bridge", Context.MODE_PRIVATE)

    var kavPackage: String
        get() = prefs.getString("kav", "") ?: ""
        set(v) = prefs.edit().putString("kav", v).apply()

    var sendArt: Boolean
        get() = prefs.getBoolean("art", true)
        set(v) = prefs.edit().putBoolean("art", v).apply()

    /** The pairing code the extension must show back with every message, so that no other app can pose as this one. */
    val token: String
        get() {
            val have = prefs.getString("token", null)
            if (have != null) return have
            return newToken()
        }

    fun newToken(): String {
        val alphabet = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
        val r = SecureRandom()
        val t = (1..8).map { alphabet[r.nextInt(alphabet.length)] }.joinToString("")
        prefs.edit().putString("token", t).apply()
        return t
    }
}
