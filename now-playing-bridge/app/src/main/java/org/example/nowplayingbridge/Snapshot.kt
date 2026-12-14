package org.example.nowplayingbridge

import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.SystemClock
import java.io.ByteArrayOutputStream

/** What is playing, at one moment: the song, and where in it. */
class Snapshot(
    val pkg: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val positionMs: Long,
    /** Wall-clock time (ms since 1970) the position was true at. */
    val positionAt: Long,
    val speed: Float,
    /** android.media.session.PlaybackState: 3 playing, 2 paused, 1 stopped, 0 nothing, 6 buffering. */
    val state: Int,
    val trackKey: String,
    val art: ByteArray?,
) {
    companion object {
        fun nothing() = Snapshot("", "", "", "", 0, 0, System.currentTimeMillis(), 0f, PlaybackState.STATE_NONE, "", null)

        private val artCache = HashMap<String, ByteArray?>()

        /** Reads one media session (a music app's "now playing"). */
        fun of(c: MediaController, withArt: Boolean): Snapshot {
            val md = c.metadata
            val ps = c.playbackState
            val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: ""
            val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: ""
            val album = md?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
            val duration = Math.max(0L, md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L)

            val state = ps?.state ?: PlaybackState.STATE_NONE
            val position = ps?.position ?: 0L
            val updated = ps?.lastPositionUpdateTime ?: 0L // elapsed-realtime clock
            val wallNow = System.currentTimeMillis()
            val positionAt = if (updated > 0) wallNow - (SystemClock.elapsedRealtime() - updated) else wallNow
            val speed = ps?.playbackSpeed ?: 1f

            val key = "${c.packageName}|$title|$artist|$duration"
            var art: ByteArray? = null
            if (withArt) {
                art = synchronized(artCache) {
                    if (artCache.containsKey(key)) artCache[key] else {
                        val bmp = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
                        val bytes = bmp?.let { small(it) }
                        if (artCache.size > 20) artCache.clear()
                        artCache[key] = bytes
                        bytes
                    }
                }
            }
            return Snapshot(c.packageName, title, artist, album, duration, position, positionAt, speed, state, key, art)
        }

        /** A 96-pixel JPEG of the cover: a few kilobytes, which a broadcast carries easily. */
        private fun small(src: Bitmap): ByteArray? = try {
            val side = 96
            val scaled = Bitmap.createScaledBitmap(src, side, side, true)
            ByteArrayOutputStream().use {
                scaled.compress(Bitmap.CompressFormat.JPEG, 70, it)
                it.toByteArray()
            }
        } catch (e: Exception) {
            null
        }
    }
}
