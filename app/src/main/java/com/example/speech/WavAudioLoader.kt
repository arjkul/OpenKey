package com.example.speech

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request

data class DecodedWavAudio(
    val pcm16kMono: ShortArray,
    val originalSampleRate: Int,
    val originalChannels: Int,
    val durationMs: Long
)

object WavAudioLoader {

    const val TARGET_SAMPLE_RATE = 16_000

    /**
     * Decodes a standard PCM WAV stream (8-bit or 16-bit, mono or multi-channel, any sample rate)
     * and converts/resamples it to 16 kHz mono 16-bit signed PCM for Vosk & Sherpa-ONNX.
     */
    fun readWavAs16kMono(inputStream: InputStream): DecodedWavAudio {
        val bytes = BufferedInputStream(inputStream).use { it.readBytes() }
        if (bytes.size < 44) {
            throw IllegalArgumentException("Audio file is too small to be a valid WAV file.")
        }
        val riff = String(bytes, 0, 4, Charsets.US_ASCII)
        val wave = String(bytes, 8, 4, Charsets.US_ASCII)
        if (riff != "RIFF" || wave != "WAVE") {
            throw IllegalArgumentException("Unsupported audio format. Please select a standard PCM .wav file.")
        }

        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var offset = 12
        var audioFormat = 0
        var numChannels = 0
        var sampleRate = 0
        var bitsPerSample = 0
        var dataOffset = -1
        var dataSize = 0

        while (offset + 8 <= bytes.size) {
            val chunkId = String(bytes, offset, 4, Charsets.US_ASCII)
            val chunkSize = bb.getInt(offset + 4)
            val payloadStart = offset + 8
            if (chunkSize < 0 || payloadStart > bytes.size) break

            when (chunkId) {
                "fmt " -> {
                    if (payloadStart + 16 <= bytes.size) {
                        audioFormat = bb.getShort(payloadStart).toInt() and 0xFFFF
                        numChannels = bb.getShort(payloadStart + 2).toInt() and 0xFFFF
                        sampleRate = bb.getInt(payloadStart + 4)
                        bitsPerSample = bb.getShort(payloadStart + 14).toInt() and 0xFFFF
                    }
                }
                "data" -> {
                    dataOffset = payloadStart
                    dataSize = minOf(chunkSize, bytes.size - payloadStart)
                }
            }
            // Chunks are word-aligned (even byte size)
            val paddedSize = chunkSize + (chunkSize and 1)
            offset = payloadStart + paddedSize
        }

        if (audioFormat != 1 && audioFormat != 3) {
            throw IllegalArgumentException("WAV file must be uncompressed PCM (found format=$audioFormat).")
        }
        if (numChannels <= 0 || sampleRate <= 0 || dataOffset < 0 || dataSize <= 0) {
            throw IllegalArgumentException("Incomplete WAV header or empty audio data.")
        }

        val monoOriginal = decodeToMonoShorts(
            bytes = bytes,
            dataOffset = dataOffset,
            dataSize = dataSize,
            audioFormat = audioFormat,
            numChannels = numChannels,
            bitsPerSample = bitsPerSample
        )

        val pcm16k = if (sampleRate == TARGET_SAMPLE_RATE) {
            monoOriginal
        } else {
            resampleLinear(monoOriginal, sampleRate, TARGET_SAMPLE_RATE)
        }
        val durationMs = ((pcm16k.size.toLong() * 1000L) / TARGET_SAMPLE_RATE).coerceAtLeast(1L)

        return DecodedWavAudio(
            pcm16kMono = pcm16k,
            originalSampleRate = sampleRate,
            originalChannels = numChannels,
            durationMs = durationMs
        )
    }

    private fun decodeToMonoShorts(
        bytes: ByteArray,
        dataOffset: Int,
        dataSize: Int,
        audioFormat: Int,
        numChannels: Int,
        bitsPerSample: Int
    ): ShortArray {
        val bytesPerSample = bitsPerSample / 8
        if (bytesPerSample <= 0) {
            throw IllegalArgumentException("Unsupported bitsPerSample: $bitsPerSample")
        }
        val frameSize = bytesPerSample * numChannels
        val frameCount = dataSize / frameSize
        val out = ShortArray(frameCount)
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        for (frame in 0 until frameCount) {
            var acc = 0.0
            val framePos = dataOffset + frame * frameSize
            for (ch in 0 until numChannels) {
                val pos = framePos + ch * bytesPerSample
                val sampleFloat = when {
                    audioFormat == 1 && bitsPerSample == 16 -> bb.getShort(pos).toDouble()
                    audioFormat == 1 && bitsPerSample == 8 -> ((bytes[pos].toInt() and 0xFF) - 128) * 256.0
                    audioFormat == 3 && bitsPerSample == 32 -> (bb.getFloat(pos).coerceIn(-1f, 1f) * 32767.0)
                    else -> throw IllegalArgumentException("Unsupported WAV encoding: format=$audioFormat, bits=$bitsPerSample")
                }
                acc += sampleFloat
            }
            out[frame] = (acc / numChannels).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    fun resampleLinear(input: ShortArray, fromRate: Int, toRate: Int): ShortArray {
        if (input.isEmpty() || fromRate == toRate) return input
        val ratio = fromRate.toDouble() / toRate.toDouble()
        val outLength = (input.size / ratio).roundToInt().coerceAtLeast(1)
        val out = ShortArray(outLength)
        for (i in 0 until outLength) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, input.lastIndex)
            val idx1 = (idx0 + 1).coerceIn(0, input.lastIndex)
            val frac = srcPos - idx0
            val interpolated = input[idx0] * (1.0 - frac) + input[idx1] * frac
            out[i] = interpolated.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }
}

class SampleSpeechAudioProvider(private val context: Context) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    /**
     * Loads a real human-spoken 16 kHz English WAV sample (cached on disk after first fetch),
     * falling back to on-device Android TTS synthesis if offline.
     */
    suspend fun loadRealHumanSample(): Pair<DecodedWavAudio, String> = withContext(Dispatchers.IO) {
        val cachedFile = File(context.cacheDir, "handykey_sample_en.wav")
        if (!cachedFile.exists() || cachedFile.length() < 1000L) {
            val fetched = runCatching {
                val req = Request.Builder().url(SAMPLE_HUMAN_WAV_URL).build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val body = resp.body ?: error("Empty sample audio body")
                    FileOutputStream(cachedFile).use { fos ->
                        body.byteStream().copyTo(fos)
                    }
                }
            }.isSuccess

            if (!fetched) {
                cachedFile.delete()
                val ttsAudio = synthesizeWithAndroidTts(DEFAULT_TTS_PHRASE)
                return@withContext ttsAudio to "On-Device TTS Speech"
            }
        }
        val decoded = cachedFile.inputStream().use { WavAudioLoader.readWavAs16kMono(it) }
        decoded to "Sample Human Voice (en.wav)"
    }

    /**
     * Uses Android's built-in TextToSpeech.synthesizeToFile to generate a real spoken WAV clip
     * locally on device (zero network, zero mic permissions required).
     */
    suspend fun synthesizeWithAndroidTts(phrase: String = DEFAULT_TTS_PHRASE): DecodedWavAudio =
        withContext(Dispatchers.IO) {
            val outFile = File(context.cacheDir, "handykey_tts_sample.wav")
            if (outFile.exists()) outFile.delete()

            withTimeout(12_000L) {
                suspendCancellableCoroutine { cont ->
                    var tts: TextToSpeech? = null
                    val utteranceId = "hk_${UUID.randomUUID()}"

                    fun cleanup() {
                        runCatching { tts?.stop() }
                        runCatching { tts?.shutdown() }
                    }

                    cont.invokeOnCancellation { cleanup() }

                    tts = TextToSpeech(context) { status ->
                        if (status != TextToSpeech.SUCCESS) {
                            cleanup()
                            if (cont.isActive) {
                                cont.resumeWithException(
                                    IllegalStateException("Android Text-to-Speech engine is unavailable on this device.")
                                )
                            }
                            return@TextToSpeech
                        }
                        val engine = tts ?: return@TextToSpeech
                        engine.language = Locale.US
                        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(id: String?) = Unit

                            override fun onDone(id: String?) {
                                cleanup()
                                if (cont.isActive) cont.resume(Unit)
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(id: String?) {
                                cleanup()
                                if (cont.isActive) {
                                    cont.resumeWithException(IllegalStateException("TTS synthesis failed."))
                                }
                            }

                            override fun onError(id: String?, errorCode: Int) {
                                cleanup()
                                if (cont.isActive) {
                                    cont.resumeWithException(IllegalStateException("TTS synthesis failed (code $errorCode)."))
                                }
                            }
                        })

                        val res = engine.synthesizeToFile(phrase, Bundle(), outFile, utteranceId)
                        if (res != TextToSpeech.SUCCESS) {
                            cleanup()
                            if (cont.isActive) {
                                cont.resumeWithException(IllegalStateException("Could not start TTS WAV synthesis."))
                            }
                        }
                    }
                }
            }

            if (!outFile.exists() || outFile.length() < 44L) {
                throw IllegalStateException("TTS did not produce a valid WAV file.")
            }
            outFile.inputStream().use { WavAudioLoader.readWavAs16kMono(it) }
        }

    suspend fun loadFromUri(uri: Uri): DecodedWavAudio = withContext(Dispatchers.IO) {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to read selected audio file.")
        stream.use { WavAudioLoader.readWavAs16kMono(it) }
    }

    companion object {
        private const val SAMPLE_HUMAN_WAV_URL =
            "https://huggingface.co/csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8/resolve/main/test_wavs/en.wav"
        const val DEFAULT_TTS_PHRASE =
            "Hello HandyKey, testing local offline speech transcription directly on this phone."
    }
}
