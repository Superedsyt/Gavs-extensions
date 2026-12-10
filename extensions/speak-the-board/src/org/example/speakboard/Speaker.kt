package org.example.speakboard

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener

/** Android's own text-to-speech, started when first needed and let go a minute and a half after the last words. */
class Speaker(private val context: Context, private val l: L) {
    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ready = false
    private var queued: Triple<String, Int, (String) -> Unit>? = null

    @Volatile var speaking = false
        private set

    private val letGo = Runnable {
        tts?.shutdown()
        tts = null
        ready = false
        speaking = false
    }

    fun speak(text: String, ratePercent: Int, onProblem: (String) -> Unit) {
        main.post {
            main.removeCallbacks(letGo)
            val engine = tts
            if (engine != null && ready) {
                say(engine, text, ratePercent, onProblem)
            } else {
                queued = Triple(text, ratePercent, onProblem)
                if (engine == null) {
                    tts = TextToSpeech(context) { status ->
                        main.post {
                            if (status == TextToSpeech.SUCCESS) {
                                ready = true
                                val e = tts
                                val q = queued
                                queued = null
                                if (e != null && q != null) say(e, q.first, q.second, q.third)
                            } else {
                                queued?.third?.invoke(l.t("Android's text-to-speech isn't available.", "הקראה של אנדרואיד אינה זמינה."))
                                queued = null
                                tts = null
                            }
                        }
                    }
                }
            }
        }
    }

    private fun say(e: TextToSpeech, text: String, ratePercent: Int, onProblem: (String) -> Unit) {
        val r = e.setLanguage(l.locale)
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            onProblem(l.t("This phone has no English voice. Add one in Android's Text-to-speech settings.", "אין בטלפון קול בעברית. הוסיפו אחד בהגדרות ההקראה של אנדרואיד."))
            return
        }
        e.setSpeechRate(ratePercent / 100f)
        e.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { speaking = true }
            override fun onDone(utteranceId: String?) { speaking = false; main.postDelayed(letGo, 90_000) }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { speaking = false }
        })
        speaking = true
        e.speak(text, TextToSpeech.QUEUE_FLUSH, null, "board")
    }

    fun stop() {
        main.post {
            tts?.stop()
            speaking = false
            main.postDelayed(letGo, 90_000)
        }
    }
}
