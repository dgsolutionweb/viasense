package com.scanner.obd.ui

import android.Manifest
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** Speaks and listens for [MessageTalk], with whatever is playing paused meanwhile. */
class CarVoice(private val context: Context, private val onBusy: (Boolean) -> Unit) : TalkAudio {
    private val main = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val ears = VoiceListener(context)
    private var tts: TextToSpeech? = null
    private var ready = false
    private var waiting: (() -> Unit)? = null
    private var turn = 0
    private var after: (() -> Unit)? = null
    /** speaking or listening, with the music paused */
    var busy = false
        private set
    private var focus: AudioFocusRequest? = null

    override val heard: String get() = ears.heard
    override val level: Float get() = ears.level
    override val canListen: Boolean get() = MediaLibrary.has(context, Manifest.permission.RECORD_AUDIO)
    val inCall: Boolean get() = audio.mode != AudioManager.MODE_NORMAL

    override fun say(text: String, then: () -> Unit) {
        takeSpeakers()
        val id = "${++turn}"
        after = then
        speakWhenReady { voice ->
            if (id != "$turn") return@speakWhenReady
            val queued = voice != null && voice.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.SUCCESS
            // no voice on this device: the text is on screen, give time to read it
            if (!queued) main.postDelayed({ done(id) }, 1500)
        }
    }

    private fun speakWhenReady(speak: (TextToSpeech?) -> Unit) {
        if (ready) return speak(tts)
        waiting = { speak(tts.takeIf { ready }) }
        if (tts != null) return
        tts = TextToSpeech(context.applicationContext) { status ->
            main.post {
                val voice = tts ?: return@post
                if (status == TextToSpeech.SUCCESS) {
                    voice.language = Locale.forLanguageTag("pt-BR")
                    voice.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) = Unit
                        override fun onDone(id: String?) = finished(id)
                        @Deprecated("Deprecated in Java")
                        override fun onError(id: String?) = finished(id)
                        override fun onError(id: String?, errorCode: Int) = finished(id)
                    })
                    ready = true
                } else {
                    voice.shutdown()
                }
                waiting?.invoke()
                waiting = null
                // a later message tries again
                if (!ready) tts = null
            }
        }
    }

    private fun finished(id: String?) {
        main.post { done(id) }
    }

    private fun done(id: String?) {
        if (id != "$turn") return
        after?.also { after = null }?.invoke()
    }

    override fun listen(longSentence: Boolean, onHeard: (String) -> Unit, onFail: (String) -> Unit) {
        takeSpeakers()
        ears.start(onHeard, onFail, patient = longSentence)
    }

    override fun hush() {
        turn++
        after = null
        waiting = null
        if (ready) tts?.stop()
        ears.cancel()
    }

    override fun stop() {
        hush()
        if (!busy) return
        busy = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) focus?.let(audio::abandonAudioFocusRequest)
        else @Suppress("DEPRECATION") audio.abandonAudioFocus(null)
        onBusy(false)
    }

    private fun takeSpeakers() {
        if (busy) return
        busy = true
        onBusy(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
                )
                .build()
            focus = request
            audio.requestAudioFocus(request)
        } else {
            @Suppress("DEPRECATION")
            audio.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        }
    }

    fun release() {
        stop()
        tts?.shutdown()
        tts = null
        ready = false
    }
}
