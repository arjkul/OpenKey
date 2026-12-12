package com.example.speech

import android.content.Context
import android.util.Log
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.audio.AudioSource
import com.google.mlkit.genai.speechrecognition.SpeechRecognition
import com.google.mlkit.genai.speechrecognition.SpeechRecognizer
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerOptions
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerResponse
import com.google.mlkit.genai.speechrecognition.speechRecognizerOptions
import com.google.mlkit.genai.speechrecognition.speechRecognizerRequest
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AiCoreSpeechEngine(
    @Suppress("UNUSED_PARAMETER") private val context: Context
) {
    private var activeClient: SpeechRecognizer? = null

    private fun buildClient(advanced: Boolean, locale: Locale): SpeechRecognizer {
        val options = speechRecognizerOptions {
            this.locale = locale
            preferredMode = if (advanced) {
                SpeechRecognizerOptions.Mode.MODE_ADVANCED
            } else {
                SpeechRecognizerOptions.Mode.MODE_BASIC
            }
        }
        return SpeechRecognition.getClient(options)
    }

    suspend fun checkStatus(
        advanced: Boolean,
        locale: Locale = Locale.US
    ): AiCoreCapabilityStatus = withContext(Dispatchers.IO) {
        var client: SpeechRecognizer? = null
        try {
            client = buildClient(advanced, locale)
            mapFeatureStatus(client.checkStatus())
        } catch (t: Throwable) {
            Log.w(TAG, "AI Core speech status unavailable: ${t.message}")
            AiCoreCapabilityStatus.UNAVAILABLE
        } finally {
            runCatching { client?.close() }
        }
    }

    fun downloadModel(
        advanced: Boolean,
        locale: Locale = Locale.US
    ): Flow<AiCoreDownloadProgress> = flow {
        val client = try {
            buildClient(advanced, locale)
        } catch (t: Throwable) {
            emit(AiCoreDownloadProgress.Failed(t.message ?: "AI Core unavailable on this device"))
            return@flow
        }
        try {
            client.download().collect { status ->
                when (status) {
                    is DownloadStatus.DownloadStarted -> emit(AiCoreDownloadProgress.Started)
                    is DownloadStatus.DownloadProgress -> emit(
                        AiCoreDownloadProgress.Progress(status.totalBytesDownloaded)
                    )
                    is DownloadStatus.DownloadCompleted -> emit(AiCoreDownloadProgress.Completed)
                    is DownloadStatus.DownloadFailed -> emit(
                        AiCoreDownloadProgress.Failed(
                            status.e.message ?: "AI Core download failed"
                        )
                    )
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            emit(AiCoreDownloadProgress.Failed(t.message ?: "AI Core download error"))
        } finally {
            runCatching { client.close() }
        }
    }.flowOn(Dispatchers.IO)

    fun startListening(
        advanced: Boolean,
        locale: Locale = Locale.US
    ): Flow<TranscriptionEvent> = channelFlow {
        val badge = if (advanced) "AI Core · Nano" else "AI Core · Basic"
        send(TranscriptionEvent.Preparing)

        val client = try {
            buildClient(advanced, locale)
        } catch (t: Throwable) {
            send(TranscriptionEvent.Error("AI Core speech client unavailable: ${t.message}"))
            return@channelFlow
        }
        activeClient = client

        try {
            val status = client.checkStatus()
            if (status == FeatureStatus.UNAVAILABLE) {
                send(TranscriptionEvent.Error("AI Core speech model is unavailable on this device"))
                return@channelFlow
            }
            if (status == FeatureStatus.DOWNLOADABLE || status == FeatureStatus.DOWNLOADING) {
                send(TranscriptionEvent.InfoNotice("Downloading AI Core speech model…"))
                client.download().collect { dl ->
                    if (dl is DownloadStatus.DownloadFailed) {
                        throw IllegalStateException(dl.e.message ?: "AI Core download failed")
                    }
                }
            }

            send(TranscriptionEvent.Listening(badge))

            val request = speechRecognizerRequest {
                audioSource = AudioSource.fromMic()
            }

            val accumulated = StringBuilder()
            var lastPartial = ""

            val pulseJob = launch {
                var phase = 0
                while (true) {
                    kotlinx.coroutines.delay(95L)
                    phase = (phase + 1) % 8
                    val level = if (lastPartial.isNotEmpty()) {
                        0.45f + (phase % 4) * 0.13f
                    } else {
                        0.18f + (phase % 3) * 0.08f
                    }
                    trySend(TranscriptionEvent.Amplitude(level))
                }
            }

            try {
                client.startRecognition(request).collect { response ->
                    when (response) {
                        is SpeechRecognizerResponse.PartialTextResponse -> {
                            lastPartial = response.text.trim()
                            val combined = joinTranscript(accumulated.toString(), lastPartial)
                            if (combined.isNotEmpty()) {
                                send(TranscriptionEvent.Partial(combined))
                            }
                        }
                        is SpeechRecognizerResponse.FinalTextResponse -> {
                            val segment = response.text.trim()
                            if (segment.isNotEmpty()) {
                                if (accumulated.isNotEmpty()) accumulated.append(' ')
                                accumulated.append(segment)
                                lastPartial = ""
                                send(TranscriptionEvent.Partial(accumulated.toString()))
                            }
                        }
                        is SpeechRecognizerResponse.ErrorResponse -> {
                            send(
                                TranscriptionEvent.Error(
                                    response.e.message ?: "AI Core speech recognition error"
                                )
                            )
                        }
                        else -> Unit
                    }
                }
            } finally {
                pulseJob.cancel()
            }

            val finalCombined = joinTranscript(accumulated.toString(), lastPartial)
            if (finalCombined.isNotEmpty()) {
                send(TranscriptionEvent.Final(finalCombined, badge))
            }
        } catch (ce: CancellationException) {
            runCatching { client.stopRecognition() }
            throw ce
        } catch (t: Throwable) {
            send(TranscriptionEvent.Error(t.message ?: "AI Core speech recognition failed"))
        } finally {
            runCatching { client.stopRecognition() }
            runCatching { client.close() }
            if (activeClient === client) {
                activeClient = null
            }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun stop() {
        val client = activeClient ?: return
        withContext(Dispatchers.IO) {
            runCatching { client.stopRecognition() }
        }
    }

    private fun joinTranscript(committed: String, partial: String): String {
        return when {
            committed.isBlank() -> partial.trim()
            partial.isBlank() -> committed.trim()
            else -> "${committed.trim()} ${partial.trim()}"
        }
    }

    companion object {
        private const val TAG = "AiCoreSpeechEngine"

        fun mapFeatureStatus(status: Int): AiCoreCapabilityStatus = when (status) {
            FeatureStatus.AVAILABLE -> AiCoreCapabilityStatus.AVAILABLE
            FeatureStatus.DOWNLOADABLE -> AiCoreCapabilityStatus.DOWNLOADABLE
            FeatureStatus.DOWNLOADING -> AiCoreCapabilityStatus.DOWNLOADING
            else -> AiCoreCapabilityStatus.UNAVAILABLE
        }
    }
}
