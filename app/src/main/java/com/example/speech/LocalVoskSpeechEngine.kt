package com.example.speech

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer

class LocalVoskSpeechEngine {

    private val shouldStop = AtomicBoolean(false)
    private var cachedModelPath: String? = null
    private var cachedModel: Model? = null

    fun requestStop() {
        shouldStop.set(true)
    }

    @Synchronized
    private fun loadOrReuseModel(modelDirPath: String): Model {
        val resolvedDir = locateVoskModelDir(File(modelDirPath))
            ?: throw IllegalStateException("Vosk model config not found in $modelDirPath. Try re-downloading.")
        val canonicalPath = resolvedDir.absolutePath

        if (cachedModelPath == canonicalPath && cachedModel != null) {
            return cachedModel!!
        }
        runCatching { cachedModel?.close() }
        cachedModel = null
        cachedModelPath = null
        runCatching { LibVosk.setLogLevel(LogLevel.WARNINGS) }
        val model = Model(canonicalPath)
        cachedModel = model
        cachedModelPath = canonicalPath
        return model
    }

    @Synchronized
    fun releaseCachedModel() {
        runCatching { cachedModel?.close() }
        cachedModel = null
        cachedModelPath = null
    }

    @SuppressLint("MissingPermission")
    fun startListening(
        modelDirPath: String,
        modelDisplayName: String
    ): Flow<TranscriptionEvent> = flow {
        shouldStop.set(false)
        emit(TranscriptionEvent.Preparing)

        val dir = File(modelDirPath)
        if (!dir.exists() || !dir.isDirectory) {
            emit(TranscriptionEvent.Error("Local Vosk model files are missing. Re-download in Models."))
            return@flow
        }

        val model = try {
            loadOrReuseModel(dir.absolutePath)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to load Vosk model from $modelDirPath", t)
            emit(TranscriptionEvent.Error("Could not initialize Vosk model: ${t.message}"))
            return@flow
        }

        val sampleRate = 16_000
        val recorder = openBestAudioRecord(sampleRate)
        if (recorder == null) {
            emit(TranscriptionEvent.Error("Could not open microphone at 16kHz. Check microphone permission."))
            return@flow
        }

        var recognizer: Recognizer? = null
        try {
            recognizer = Recognizer(model, sampleRate.toFloat())
            recorder.startRecording()
            if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                emit(TranscriptionEvent.Error("Microphone failed to start recording."))
                return@flow
            }
            emit(TranscriptionEvent.Listening(modelDisplayName))

            val buffer = ShortArray(2048)
            val committedBuilder = StringBuilder()
            var lastPartial = ""
            var nonZeroAudioSeen = false
            var silenceWarningSent = false
            val startedAt = System.currentTimeMillis()

            while (!shouldStop.get() && currentCoroutineContext().isActive) {
                val readCount = recorder.read(buffer, 0, buffer.size)
                if (readCount <= 0) continue

                var maxPeak = 0
                for (i in 0 until readCount) {
                    val v = abs(buffer[i].toInt())
                    if (v > maxPeak) maxPeak = v
                }
                if (maxPeak > 30) {
                    nonZeroAudioSeen = true
                } else if (!nonZeroAudioSeen && !silenceWarningSent &&
                    System.currentTimeMillis() - startedAt > 2800L
                ) {
                    silenceWarningSent = true
                    emit(
                        TranscriptionEvent.InfoNotice(
                            "Microphone audio is silent — check device/emulator mic input"
                        )
                    )
                }

                emit(TranscriptionEvent.Amplitude(computeNormalizedRms(buffer, readCount)))

                val isFinalSegment = recognizer.acceptWaveForm(buffer, readCount)
                if (isFinalSegment) {
                    val segment = parseJsonField(recognizer.result, "text")
                    if (segment.isNotBlank()) {
                        if (committedBuilder.isNotEmpty()) committedBuilder.append(' ')
                        committedBuilder.append(segment)
                        lastPartial = ""
                        emit(TranscriptionEvent.Partial(committedBuilder.toString()))
                    }
                } else {
                    val partial = parseJsonField(recognizer.partialResult, "partial")
                    if (partial != lastPartial) {
                        lastPartial = partial
                        val combined = joinTranscript(committedBuilder.toString(), partial)
                        if (combined.isNotBlank()) {
                            emit(TranscriptionEvent.Partial(combined))
                        }
                    }
                }
            }

            val tailSegment = parseJsonField(recognizer.finalResult, "text")
            val finalText = joinTranscript(committedBuilder.toString(), tailSegment.ifBlank { lastPartial })
            if (finalText.isNotBlank()) {
                emit(TranscriptionEvent.Final(finalText, modelDisplayName))
            } else if (!nonZeroAudioSeen) {
                emit(
                    TranscriptionEvent.Error(
                        "No microphone signal received. Check emulator/phone mic input."
                    )
                )
            } else {
                emit(TranscriptionEvent.InfoNotice("No words recognized — try speaking closer to the mic."))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.e(TAG, "Local Vosk transcription error", t)
            emit(TranscriptionEvent.Error(t.message ?: "Local Vosk recognition failed"))
        } finally {
            runCatching {
                if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    recorder.stop()
                }
            }
            runCatching { recorder.release() }
            runCatching { recognizer?.close() }
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Feeds real 16 kHz mono PCM speech audio directly into the local Vosk Recognizer
     * so users can verify offline transcription without needing live mic passthrough.
     */
    fun transcribePcm(
        modelDirPath: String,
        modelDisplayName: String,
        pcm16k: ShortArray,
        sourceLabel: String
    ): Flow<TranscriptionEvent> = flow {
        emit(TranscriptionEvent.Preparing)
        val model = try {
            loadOrReuseModel(modelDirPath)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to load Vosk model from $modelDirPath", t)
            emit(TranscriptionEvent.Error("Could not initialize Vosk model: ${t.message}"))
            return@flow
        }

        var recognizer: Recognizer? = null
        try {
            val audioSecs = pcm16k.size / 16_000f
            emit(
                TranscriptionEvent.InfoNotice(
                    "Running $modelDisplayName on %.1fs $sourceLabel…".format(audioSecs)
                )
            )
            recognizer = Recognizer(model, 16_000f)
            val startMs = System.currentTimeMillis()
            val committedBuilder = StringBuilder()
            val chunkSize = 4096
            var offset = 0

            while (offset < pcm16k.size && currentCoroutineContext().isActive) {
                val len = minOf(chunkSize, pcm16k.size - offset)
                val slice = pcm16k.copyOfRange(offset, offset + len)
                offset += len
                if (recognizer.acceptWaveForm(slice, len)) {
                    val seg = parseJsonField(recognizer.result, "text")
                    if (seg.isNotBlank()) {
                        if (committedBuilder.isNotEmpty()) committedBuilder.append(' ')
                        committedBuilder.append(seg)
                        emit(TranscriptionEvent.Partial(committedBuilder.toString()))
                    }
                }
            }

            val tail = parseJsonField(recognizer.finalResult, "text")
            val finalText = joinTranscript(committedBuilder.toString(), tail)
            val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)

            if (finalText.isNotBlank()) {
                emit(
                    TranscriptionEvent.InfoNotice(
                        "Decoded %.1fs $sourceLabel in ${elapsedMs}ms · Vosk".format(audioSecs)
                    )
                )
                emit(TranscriptionEvent.Final(finalText, modelDisplayName))
            } else {
                emit(TranscriptionEvent.Error("Vosk did not recognize speech in $sourceLabel (${elapsedMs}ms)."))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.e(TAG, "Local Vosk PCM transcription error", t)
            emit(TranscriptionEvent.Error(t.message ?: "Local Vosk recognition failed"))
        } finally {
            runCatching { recognizer?.close() }
        }
    }.flowOn(Dispatchers.IO)

    private fun computeNormalizedRms(buffer: ShortArray, count: Int): Float {
        var sum = 0.0
        for (i in 0 until count) {
            val v = buffer[i].toDouble()
            sum += v * v
        }
        val rms = sqrt(sum / count.coerceAtLeast(1))
        return ((rms / 5000.0).toFloat()).coerceIn(0.05f, 1.0f)
    }

    private fun parseJsonField(rawJson: String?, field: String): String {
        if (rawJson.isNullOrBlank()) return ""
        return runCatching {
            JSONObject(rawJson).optString(field, "").trim()
        }.getOrDefault("")
    }

    private fun joinTranscript(committed: String, tail: String): String {
        return when {
            committed.isBlank() -> tail.trim()
            tail.isBlank() -> committed.trim()
            else -> "${committed.trim()} ${tail.trim()}"
        }
    }

    companion object {
        private const val TAG = "LocalVoskSpeechEngine"

        fun locateVoskModelDir(root: File): File? {
            if (!root.exists() || !root.isDirectory) return null
            if (File(root, "conf").isDirectory || File(root, "am").isDirectory) {
                return root
            }
            return root.listFiles()
                ?.filter { it.isDirectory && !it.name.startsWith(".") && it.name != "__MACOSX" }
                ?.firstNotNullOfOrNull { locateVoskModelDir(it) }
        }

        @SuppressLint("MissingPermission")
        fun openBestAudioRecord(sampleRate: Int): AudioRecord? {
            val minBuffer = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val sources = listOf(
                MediaRecorder.AudioSource.MIC,
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                MediaRecorder.AudioSource.DEFAULT
            )
            for (source in sources) {
                val rec = runCatching {
                    AudioRecord(
                        source,
                        sampleRate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        minBuffer * 2
                    )
                }.getOrNull()
                if (rec != null && rec.state == AudioRecord.STATE_INITIALIZED) {
                    return rec
                }
                runCatching { rec?.release() }
            }
            return null
        }
    }
}
