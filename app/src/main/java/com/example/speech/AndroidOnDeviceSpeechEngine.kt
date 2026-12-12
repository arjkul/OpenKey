package com.example.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

class AndroidOnDeviceSpeechEngine(private val context: Context) {

    private var activeRecognizer: SpeechRecognizer? = null

    fun isAvailable(): Boolean {
        val onDeviceAvailable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        } else {
            false
        }
        return onDeviceAvailable || SpeechRecognizer.isRecognitionAvailable(context)
    }

    fun startListening(locale: Locale = Locale.US): Flow<TranscriptionEvent> = callbackFlow {
        trySend(TranscriptionEvent.Preparing)

        val useOnDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

        val recognizer = try {
            if (useOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else if (SpeechRecognizer.isRecognitionAvailable(context)) {
                SpeechRecognizer.createSpeechRecognizer(context)
            } else {
                trySend(TranscriptionEvent.Error("No built-in Android speech recognizer found. Download a local Vosk model in Models."))
                close()
                return@callbackFlow
            }
        } catch (t: Throwable) {
            trySend(TranscriptionEvent.Error(t.message ?: "Speech recognizer unavailable"))
            close()
            return@callbackFlow
        }

        activeRecognizer = recognizer
        val engineLabel = if (useOnDevice) "Android On-Device" else "Android Speech"
        var latestPartial = ""

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                trySend(TranscriptionEvent.Listening(engineLabel))
            }

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.08f, 1.0f)
                trySend(TranscriptionEvent.Amplitude(normalized))
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() = Unit

            override fun onError(error: Int) {
                if (latestPartial.isNotBlank() &&
                    (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
                ) {
                    trySend(TranscriptionEvent.Final(latestPartial, engineLabel))
                } else if (error != SpeechRecognizer.ERROR_CLIENT) {
                    trySend(TranscriptionEvent.Error(mapError(error)))
                }
                close()
            }

            override fun onResults(results: Bundle?) {
                val best = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                val text = best.ifBlank { latestPartial }
                if (text.isNotBlank()) {
                    trySend(TranscriptionEvent.Final(text, engineLabel))
                }
                close()
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (partial.isNotBlank()) {
                    latestPartial = partial
                    trySend(TranscriptionEvent.Partial(partial))
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }

        recognizer.startListening(intent)

        awaitClose {
            runCatching { recognizer.stopListening() }
            runCatching { recognizer.destroy() }
            if (activeRecognizer === recognizer) {
                activeRecognizer = null
            }
        }
    }.flowOn(Dispatchers.Main)

    suspend fun stop() {
        withContext(Dispatchers.Main) {
            runCatching { activeRecognizer?.stopListening() }
        }
    }

    private fun mapError(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
        SpeechRecognizer.ERROR_NO_MATCH -> "No speech detected. Try speaking again."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Listening timed out with no speech."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy. Try again."
        else -> "Device speech recognition unavailable (code $error). Try a downloaded local Vosk model."
    }
}
