package com.example.speech

import android.annotation.SuppressLint
import android.media.AudioRecord
import android.util.Log
import com.example.data.model.SherpaModelArchitecture
import com.example.data.model.SpeechLanguageCatalog
import com.example.data.model.SpeechModelSpec
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineCohereTranscribeModelConfig
import com.k2fsa.sherpa.onnx.OfflineDolphinModelConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineMoonshineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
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

class LocalSherpaOnnxSpeechEngine {

    private val shouldStop = AtomicBoolean(false)
    private var cachedKey: String? = null
    private var cachedRecognizer: OfflineRecognizer? = null

    fun requestStop() {
        shouldStop.set(true)
    }

    @Synchronized
    private fun loadOrReuseRecognizer(
        modelDirPath: String,
        spec: SpeechModelSpec,
        languageOverride: String = SpeechLanguageCatalog.AUTO
    ): OfflineRecognizer {
        val arch = spec.sherpaArchitecture
            ?: throw IllegalStateException("Missing ONNX architecture for ${spec.displayName}")
        val resolvedLang = resolveRequestedLanguage(spec, languageOverride)
        val key = "$modelDirPath::${arch.name}::$resolvedLang"
        if (cachedKey == key && cachedRecognizer != null) {
            return cachedRecognizer!!
        }

        releaseCachedModel()

        val dir = File(modelDirPath)
        val missingExternal = OnnxExternalDataInspector.findMissingExternalDataFiles(dir)
        if (missingExternal.isNotEmpty()) {
            throw IllegalStateException(
                "Missing ONNX weight file(s): ${missingExternal.joinToString(", ")}. Open Models and re-download ${spec.displayName}."
            )
        }
        val files = dir.walkTopDown().filter { it.isFile }.toList()
        val tokensPath = findFile(files, listOf("tokens.txt"))
            ?: throw IllegalStateException("tokens.txt not found in downloaded model folder.")

        val numThreads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)

        val modelConfig = when (arch) {
            SherpaModelArchitecture.COHERE_TRANSCRIBE -> {
                val encoder = findOnnx(files, listOf("encoder"))
                    ?: throw IllegalStateException("Cohere encoder .onnx file missing.")
                val decoder = findOnnx(files, listOf("decoder"))
                    ?: throw IllegalStateException("Cohere decoder .onnx file missing.")
                val cohereLang = resolvedLang.takeIf { it in COHERE_SUPPORTED_LANGS } ?: "en"
                OfflineModelConfig(
                    cohereTranscribe = OfflineCohereTranscribeModelConfig(
                        encoder = encoder,
                        decoder = decoder,
                        language = cohereLang,
                        usePunct = true,
                        useItn = true
                    ),
                    tokens = tokensPath,
                    numThreads = numThreads,
                    provider = "cpu",
                    debug = false
                )
            }

            SherpaModelArchitecture.NEMO_TRANSDUCER -> {
                val encoder = findOnnx(files, listOf("encoder"))
                    ?: throw IllegalStateException("Parakeet/Transducer encoder .onnx missing.")
                val decoder = findOnnx(files, listOf("decoder"))
                    ?: throw IllegalStateException("Parakeet/Transducer decoder .onnx missing.")
                val joiner = findOnnx(files, listOf("joiner"))
                    ?: throw IllegalStateException("Parakeet/Transducer joiner .onnx missing.")
                OfflineModelConfig(
                    transducer = OfflineTransducerModelConfig(
                        encoder = encoder,
                        decoder = decoder,
                        joiner = joiner
                    ),
                    modelType = "nemo_transducer",
                    tokens = tokensPath,
                    numThreads = numThreads,
                    provider = "cpu",
                    debug = false
                )
            }

            SherpaModelArchitecture.MOONSHINE -> {
                val preprocessor = findOnnx(files, listOf("preprocess"))
                    ?: throw IllegalStateException("Moonshine preprocess .onnx missing.")
                val encoder = findOnnx(files, listOf("encode"))
                    ?: throw IllegalStateException("Moonshine encode .onnx missing.")
                val uncached = findOnnx(files, listOf("uncached_decode"))
                    ?: throw IllegalStateException("Moonshine uncached_decode .onnx missing.")
                val cached = findOnnx(files, listOf("cached_decode"))
                    ?: throw IllegalStateException("Moonshine cached_decode .onnx missing.")
                OfflineModelConfig(
                    moonshine = OfflineMoonshineModelConfig(
                        preprocessor = preprocessor,
                        encoder = encoder,
                        uncachedDecoder = uncached,
                        cachedDecoder = cached
                    ),
                    tokens = tokensPath,
                    numThreads = numThreads,
                    provider = "cpu",
                    debug = false
                )
            }

            SherpaModelArchitecture.WHISPER -> {
                val encoder = findOnnx(files, listOf("encoder"))
                    ?: throw IllegalStateException("Whisper encoder .onnx missing.")
                val decoder = findOnnx(files, listOf("decoder"))
                    ?: throw IllegalStateException("Whisper decoder .onnx missing.")
                // English-only (.en) models require "en"; multilingual Whisper accepts "" (auto) or ISO code (e.g. "hi")
                val whisperLang = if (spec.isEnglishOnlyModel()) {
                    "en"
                } else {
                    resolvedLang
                }
                OfflineModelConfig(
                    whisper = OfflineWhisperModelConfig(
                        encoder = encoder,
                        decoder = decoder,
                        language = whisperLang,
                        task = "transcribe"
                    ),
                    tokens = tokensPath,
                    numThreads = numThreads,
                    provider = "cpu",
                    debug = false
                )
            }

            SherpaModelArchitecture.SENSE_VOICE -> {
                val model = findOnnx(files, listOf("model"))
                    ?: files.firstOrNull { it.name.endsWith(".onnx") }?.absolutePath
                    ?: throw IllegalStateException("SenseVoice .onnx model missing.")
                val senseLang = resolvedLang.takeIf { it in SENSE_VOICE_SUPPORTED_LANGS } ?: ""
                OfflineModelConfig(
                    senseVoice = OfflineSenseVoiceModelConfig(
                        model = model,
                        language = senseLang,
                        useInverseTextNormalization = true
                    ),
                    tokens = tokensPath,
                    numThreads = numThreads,
                    provider = "cpu",
                    debug = false
                )
            }

            SherpaModelArchitecture.DOLPHIN_CTC -> {
                val model = findOnnx(files, listOf("model"))
                    ?: files.firstOrNull { it.name.endsWith(".onnx") }?.absolutePath
                    ?: throw IllegalStateException("Dolphin CTC .onnx model missing.")
                OfflineModelConfig(
                    dolphin = OfflineDolphinModelConfig(
                        model = model
                    ),
                    tokens = tokensPath,
                    numThreads = numThreads,
                    provider = "cpu",
                    debug = false
                )
            }
        }

        val featureDim = when (arch) {
            SherpaModelArchitecture.COHERE_TRANSCRIBE,
            SherpaModelArchitecture.NEMO_TRANSDUCER -> 128
            else -> 80
        }

        val config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = 16_000, featureDim = featureDim),
            modelConfig = modelConfig
        )

        val recognizer = OfflineRecognizer(assetManager = null, config = config)
        cachedRecognizer = recognizer
        cachedKey = key
        return recognizer
    }

    @Synchronized
    fun releaseCachedModel() {
        runCatching { cachedRecognizer?.release() }
        cachedRecognizer = null
        cachedKey = null
    }

    @SuppressLint("MissingPermission")
    fun startListening(
        modelDirPath: String,
        spec: SpeechModelSpec,
        languageOverride: String = SpeechLanguageCatalog.AUTO
    ): Flow<TranscriptionEvent> = flow {
        shouldStop.set(false)
        emit(TranscriptionEvent.Preparing)

        val recognizer = try {
            loadOrReuseRecognizer(modelDirPath, spec, languageOverride)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed initializing Sherpa-ONNX model ${spec.id}", t)
            emit(TranscriptionEvent.Error("Could not load ${spec.displayName}: ${t.message}"))
            return@flow
        }

        val sampleRate = 16_000
        val recorder = LocalVoskSpeechEngine.openBestAudioRecord(sampleRate)
        if (recorder == null) {
            emit(TranscriptionEvent.Error("Could not open microphone at 16kHz. Check microphone permission."))
            return@flow
        }

        try {
            recorder.startRecording()
            if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                emit(TranscriptionEvent.Error("Microphone failed to start recording."))
                return@flow
            }
            emit(TranscriptionEvent.Listening(spec.shortBadge))

            val pcmChunks = ArrayList<ShortArray>()
            var totalSamples = 0
            val maxSamples = sampleRate * 60 // cap single utterance buffer at 60s
            val readBuffer = ShortArray(2048)

            var nonZeroAudioSeen = false
            var silenceWarningSent = false
            val startedAt = System.currentTimeMillis()
            var lastPreviewAt = startedAt

            // Fast models (Moonshine, Whisper, SenseVoice, Dolphin CTC) can run rolling partial previews while speaking
            val enableLivePreview = spec.sherpaArchitecture in setOf(
                SherpaModelArchitecture.MOONSHINE,
                SherpaModelArchitecture.WHISPER,
                SherpaModelArchitecture.SENSE_VOICE,
                SherpaModelArchitecture.DOLPHIN_CTC
            )

            while (!shouldStop.get() && currentCoroutineContext().isActive) {
                val readCount = recorder.read(readBuffer, 0, readBuffer.size)
                if (readCount <= 0) continue

                var maxPeak = 0
                for (i in 0 until readCount) {
                    val v = abs(readBuffer[i].toInt())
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

                emit(TranscriptionEvent.Amplitude(computeRms(readBuffer, readCount)))

                if (totalSamples < maxSamples) {
                    val copy = readBuffer.copyOf(readCount)
                    pcmChunks.add(copy)
                    totalSamples += readCount
                }

                val now = System.currentTimeMillis()
                if (enableLivePreview && nonZeroAudioSeen &&
                    totalSamples >= sampleRate &&
                    now - lastPreviewAt >= 2000L
                ) {
                    lastPreviewAt = now
                    val previewText = runCatching {
                        decodeAudio(recognizer, toFloatSamples(pcmChunks, totalSamples), sampleRate)
                    }.getOrNull().orEmpty()
                    if (previewText.isNotBlank()) {
                        emit(TranscriptionEvent.Partial(previewText))
                    }
                }
            }

            // Stop capture before running final high-accuracy decode
            runCatching {
                if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    recorder.stop()
                }
            }

            if (totalSamples < sampleRate / 5 || !nonZeroAudioSeen) {
                emit(
                    TranscriptionEvent.Error(
                        if (!nonZeroAudioSeen) {
                            "No microphone signal received. Check emulator/phone mic input."
                        } else {
                            "Recording was too short. Speak for a moment before stopping."
                        }
                    )
                )
                return@flow
            }

            emit(TranscriptionEvent.InfoNotice("Decoding with ${spec.shortBadge}…"))
            val samples = toFloatSamples(pcmChunks, totalSamples)
            val finalText = decodeAudio(recognizer, samples, sampleRate)

            if (finalText.isNotBlank()) {
                emit(TranscriptionEvent.Final(finalText, spec.displayName))
            } else {
                emit(
                    TranscriptionEvent.InfoNotice(
                        "No speech recognized (mic may be silent/noisy in emulator). Try Test Sample Voice in Studio."
                    )
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.e(TAG, "Sherpa-ONNX transcription error", t)
            emit(TranscriptionEvent.Error("ONNX transcription error: ${t.message}"))
        } finally {
            runCatching {
                if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    recorder.stop()
                }
            }
            runCatching { recorder.release() }
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Feeds real 16 kHz mono PCM speech audio directly into the native Sherpa-ONNX OfflineRecognizer
     * so users can verify local models even when emulator microphone passthrough is unavailable.
     */
    fun transcribePcm(
        modelDirPath: String,
        spec: SpeechModelSpec,
        pcm16k: ShortArray,
        sourceLabel: String,
        languageOverride: String = SpeechLanguageCatalog.AUTO
    ): Flow<TranscriptionEvent> = flow {
        emit(TranscriptionEvent.Preparing)
        val recognizer = try {
            loadOrReuseRecognizer(modelDirPath, spec, languageOverride)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed initializing Sherpa-ONNX model ${spec.id}", t)
            emit(TranscriptionEvent.Error("Could not load ${spec.displayName}: ${t.message}"))
            return@flow
        }

        try {
            val audioSecs = pcm16k.size / 16_000f
            emit(
                TranscriptionEvent.InfoNotice(
                    "Running ${spec.shortBadge} on %.1fs $sourceLabel…".format(audioSecs)
                )
            )
            val samples = FloatArray(pcm16k.size) { i -> pcm16k[i] / 32768.0f }
            val startMs = System.currentTimeMillis()
            val text = decodeAudio(recognizer, samples, 16_000)
            val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)

            if (text.isNotBlank()) {
                emit(
                    TranscriptionEvent.InfoNotice(
                        "Decoded %.1fs $sourceLabel in ${elapsedMs}ms · ${spec.shortBadge}".format(audioSecs)
                    )
                )
                emit(TranscriptionEvent.Final(text, spec.displayName))
            } else {
                emit(
                    TranscriptionEvent.Error(
                        "${spec.displayName} decoded empty text on $sourceLabel (${elapsedMs}ms). Try Whisper, Moonshine, Parakeet, or Vosk."
                    )
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.e(TAG, "Sherpa-ONNX PCM transcription error", t)
            emit(TranscriptionEvent.Error("ONNX transcription error: ${t.message}"))
        }
    }.flowOn(Dispatchers.IO)

    private fun decodeAudio(
        recognizer: OfflineRecognizer,
        samples: FloatArray,
        sampleRate: Int
    ): String {
        val stream = recognizer.createStream()
        return try {
            stream.acceptWaveform(samples, sampleRate)
            recognizer.decode(stream)
            sanitizeTranscript(recognizer.getResult(stream).text)
        } finally {
            runCatching { stream.release() }
        }
    }

    private fun sanitizeTranscript(raw: String): String {
        return SPECIAL_TOKEN_REGEX.replace(raw, " ")
            .let { DOLPHIN_TAG_REGEX.replace(it, " ") }
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    private fun resolveRequestedLanguage(
        spec: SpeechModelSpec,
        languageOverride: String
    ): String {
        val cleanOverride = languageOverride.substringBefore('-').trim().lowercase()
        if (cleanOverride.isNotEmpty() && cleanOverride != SpeechLanguageCatalog.AUTO) {
            return cleanOverride
        }
        val specCode = spec.shortLangCode()
        return if (specCode.isBlank() || specCode == SpeechLanguageCatalog.AUTO) {
            ""
        } else {
            specCode
        }
    }

    private fun toFloatSamples(chunks: List<ShortArray>, total: Int): FloatArray {
        val out = FloatArray(total)
        var offset = 0
        for (chunk in chunks) {
            for (sample in chunk) {
                if (offset < total) {
                    out[offset++] = sample / 32768.0f
                }
            }
        }
        return out
    }

    private fun computeRms(buffer: ShortArray, count: Int): Float {
        var sum = 0.0
        for (i in 0 until count) {
            val v = buffer[i].toDouble()
            sum += v * v
        }
        val rms = sqrt(sum / count.coerceAtLeast(1))
        return ((rms / 5000.0).toFloat()).coerceIn(0.05f, 1.0f)
    }

    private fun findFile(files: List<File>, suffixes: List<String>): String? {
        for (suffix in suffixes) {
            val match = files.firstOrNull { it.name.endsWith(suffix, ignoreCase = true) }
            if (match != null) return match.absolutePath
        }
        return null
    }

    private fun findOnnx(files: List<File>, keywords: List<String>): String? {
        val onnxFiles = files.filter { it.name.endsWith(".onnx", ignoreCase = true) }
        for (keyword in keywords) {
            // Prefer int8/q4 quantized if multiple exist
            val matches = onnxFiles.filter { it.name.contains(keyword, ignoreCase = true) }
            val preferred = matches.firstOrNull {
                it.name.contains("int8", ignoreCase = true) || it.name.contains("int4", ignoreCase = true)
            } ?: matches.firstOrNull()
            if (preferred != null) return preferred.absolutePath
        }
        return null
    }

    companion object {
        private const val TAG = "LocalSherpaOnnxEngine"
        private val SPECIAL_TOKEN_REGEX = Regex("<\\|[^|>]+\\|>")
        private val DOLPHIN_TAG_REGEX = Regex("<[a-zA-Z]{2,4}(?:-[a-zA-Z]{2,4})?>")
        private val MULTI_SPACE_REGEX = Regex("\\s+")
        private val COHERE_SUPPORTED_LANGS = setOf(
            "ar", "de", "el", "en", "es", "fr", "it", "ja", "ko", "nl", "pl", "pt", "vi", "zh"
        )
        private val SENSE_VOICE_SUPPORTED_LANGS = setOf("zh", "en", "ja", "ko", "yue")
    }
}
