package com.scanner.obd.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

/** One spoken sentence at a time. */
class VoiceListener(private val context: Context) {
    private var recognizer: SpeechRecognizer? = null

    var listening by mutableStateOf(false)
        private set
    var heard by mutableStateOf("")
        private set
    /** loudness of the voice, from 0 to 1 */
    var level by mutableFloatStateOf(0f)
        private set

    /** [patient] waits longer in a pause, for sentences made up on the spot. */
    fun start(onHeard: (String) -> Unit, onError: (String) -> Unit, patient: Boolean = false) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onError("Reconhecimento de voz não disponível neste aparelho.")
            return
        }
        cancel()
        heard = ""
        level = 0f
        listening = true
        recognizer = SpeechRecognizer.createSpeechRecognizer(context, googleRecognizer(context)).also { speech ->
            speech.setRecognitionListener(
                object : RecognitionListener {
                    override fun onPartialResults(partial: Bundle?) {
                        partial?.firstResult()?.let { heard = it }
                    }

                    override fun onResults(results: Bundle?) {
                        val said = results?.firstResult().orEmpty()
                        cancel()
                        if (said.isNotBlank()) onHeard(said) else onError("Não entendi. Tente de novo.")
                    }

                    override fun onError(error: Int) {
                        cancel()
                        onError(
                            when (error) {
                                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Não entendi. Tente de novo."
                                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Sem internet para reconhecer a voz."
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permita o uso do microfone."
                                else -> "Falha no reconhecimento de voz."
                            },
                        )
                    }

                    override fun onReadyForSpeech(params: Bundle?) = Unit
                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) {
                        level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() = Unit
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                },
            )
            speech.startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    .apply { if (patient) putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L) },
            )
        }
    }

    private fun Bundle.firstResult() = getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()

    fun cancel() {
        listening = false
        recognizer?.destroy()
        recognizer = null
    }
}

/**
 * Any assistant app may become the phone's default recognizer, and many of them do not transcribe
 * for other apps. Google's is used whenever it is there; null means the default one.
 */
private fun googleRecognizer(context: Context): ComponentName? =
    context.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
        .map { it.serviceInfo }
        .firstOrNull { it.packageName == "com.google.android.googlequicksearchbox" || it.packageName == "com.google.android.tts" }
        ?.let { ComponentName(it.packageName, it.name) }

@Composable
fun VoiceDialog(listener: VoiceListener) {
    if (!listener.listening) return
    val c = CockpitTokens.colors
    Dialog(onDismissRequest = listener::cancel) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp).clip(RoundedCornerShape(24.dp)).background(c.surface).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(64.dp).clip(CircleShape).background(c.accentSoft), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Mic, null, tint = c.accent, modifier = Modifier.size(32.dp))
            }
            Text(
                listener.heard.ifBlank { "Ouvindo..." },
                color = c.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Text(
                "\"Ligar para Maria\" · \"Navegar para casa\" · \"Próxima música\" · \"Abrir YouTube\"",
                color = c.textSecondary,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
            )
            TextButton(onClick = listener::cancel) { Text("Cancelar", color = c.accent) }
        }
    }
}
