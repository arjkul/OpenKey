package com.example.speech

import android.content.Context
import android.util.Log
import com.example.data.model.PostProcessingStrictness
import com.example.data.model.SpeechLanguageCatalog
import com.example.data.model.TextPolishTransform
import com.google.mlkit.genai.common.DownloadCallback
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.proofreading.Proofreader
import com.google.mlkit.genai.proofreading.ProofreaderOptions
import com.google.mlkit.genai.proofreading.Proofreading
import com.google.mlkit.genai.proofreading.ProofreadingRequest
import com.google.mlkit.genai.rewriting.Rewriter
import com.google.mlkit.genai.rewriting.RewriterOptions
import com.google.mlkit.genai.rewriting.Rewriting
import com.google.mlkit.genai.rewriting.RewritingRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.withContext

sealed interface PolishResult {
    data class Success(
        val text: String,
        val transform: TextPolishTransform,
        val diffSummary: String? = null,
        val wasGuardrailFallback: Boolean = false
    ) : PolishResult

    data class Unavailable(val reason: String) : PolishResult
}

class AiCoreTextPolishService(private val context: Context) {

    private fun mapToProofreaderLanguage(langCode: String): Int = when (langCode) {
        "es" -> ProofreaderOptions.Language.SPANISH
        "fr" -> ProofreaderOptions.Language.FRENCH
        "de" -> ProofreaderOptions.Language.GERMAN
        "it" -> ProofreaderOptions.Language.ITALIAN
        "ja" -> ProofreaderOptions.Language.JAPANESE
        "ko" -> ProofreaderOptions.Language.KOREAN
        else -> ProofreaderOptions.Language.ENGLISH
    }

    private fun createProofreader(language: Int = ProofreaderOptions.Language.ENGLISH): Proofreader {
        val options = ProofreaderOptions.builder(context)
            .setInputType(ProofreaderOptions.InputType.VOICE)
            .setLanguage(language)
            .build()
        return Proofreading.getClient(options)
    }

    private fun createRewriter(outputType: Int): Rewriter {
        val options = RewriterOptions.builder(context)
            .setOutputType(outputType)
            .setLanguage(RewriterOptions.Language.ENGLISH)
            .build()
        return Rewriting.getClient(options)
    }

    suspend fun checkProofreaderStatus(): AiCoreCapabilityStatus = withContext(Dispatchers.IO) {
        var client: Proofreader? = null
        try {
            client = createProofreader()
            AiCoreSpeechEngine.mapFeatureStatus(client.checkFeatureStatus().await())
        } catch (t: Throwable) {
            Log.w(TAG, "Proofreader status unavailable: ${t.message}")
            AiCoreCapabilityStatus.UNAVAILABLE
        } finally {
            runCatching { client?.close() }
        }
    }

    suspend fun checkRewriterStatus(): AiCoreCapabilityStatus = withContext(Dispatchers.IO) {
        var client: Rewriter? = null
        try {
            client = createRewriter(RewriterOptions.OutputType.PROFESSIONAL)
            AiCoreSpeechEngine.mapFeatureStatus(client.checkFeatureStatus().await())
        } catch (t: Throwable) {
            Log.w(TAG, "Rewriter status unavailable: ${t.message}")
            AiCoreCapabilityStatus.UNAVAILABLE
        } finally {
            runCatching { client?.close() }
        }
    }

    fun downloadProofreader(): Flow<AiCoreDownloadProgress> = callbackFlow {
        val client = try {
            createProofreader()
        } catch (t: Throwable) {
            trySend(AiCoreDownloadProgress.Failed(t.message ?: "Proofreader unavailable"))
            close()
            return@callbackFlow
        }
        try {
            client.downloadFeature(object : DownloadCallback {
                override fun onDownloadStarted(bytesToDownload: Long) {
                    trySend(AiCoreDownloadProgress.Started)
                }

                override fun onDownloadProgress(totalBytesDownloaded: Long) {
                    trySend(AiCoreDownloadProgress.Progress(totalBytesDownloaded))
                }

                override fun onDownloadCompleted() {
                    trySend(AiCoreDownloadProgress.Completed)
                    close()
                }

                override fun onDownloadFailed(e: GenAiException) {
                    trySend(AiCoreDownloadProgress.Failed(e.message ?: "Download failed"))
                    close()
                }
            })
        } catch (t: Throwable) {
            trySend(AiCoreDownloadProgress.Failed(t.message ?: "Download failed"))
            close()
        }
        awaitClose {
            runCatching { client.close() }
        }
    }.flowOn(Dispatchers.IO)

    fun downloadRewriter(): Flow<AiCoreDownloadProgress> = callbackFlow {
        val client = try {
            createRewriter(RewriterOptions.OutputType.PROFESSIONAL)
        } catch (t: Throwable) {
            trySend(AiCoreDownloadProgress.Failed(t.message ?: "Rewriter unavailable"))
            close()
            return@callbackFlow
        }
        try {
            client.downloadFeature(object : DownloadCallback {
                override fun onDownloadStarted(bytesToDownload: Long) {
                    trySend(AiCoreDownloadProgress.Started)
                }

                override fun onDownloadProgress(totalBytesDownloaded: Long) {
                    trySend(AiCoreDownloadProgress.Progress(totalBytesDownloaded))
                }

                override fun onDownloadCompleted() {
                    trySend(AiCoreDownloadProgress.Completed)
                    close()
                }

                override fun onDownloadFailed(e: GenAiException) {
                    trySend(AiCoreDownloadProgress.Failed(e.message ?: "Download failed"))
                    close()
                }
            })
        } catch (t: Throwable) {
            trySend(AiCoreDownloadProgress.Failed(t.message ?: "Download failed"))
            close()
        }
        awaitClose {
            runCatching { client.close() }
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Handy-style minimal-diff on-device post-processing via Android AI Core Proofreader
     * (`InputType.VOICE`). Evaluates all ranked candidates through [MinimalDiffPostProcessor]
     * so punctuation, capitalization, and clear speech typos are fixed while the speaker's
     * wording, numbers, and custom dictionary terms stay intact.
     */
    suspend fun postProcessMinimal(
        input: String,
        speechLanguageCode: String = SpeechLanguageCatalog.AUTO,
        strictness: PostProcessingStrictness = PostProcessingStrictness.STRICT,
        protectedTerms: List<String> = emptyList()
    ): PolishResult = withContext(Dispatchers.IO) {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return@withContext PolishResult.Unavailable("Nothing to proofread")

        val resolvedLangCode = MinimalDiffPostProcessor.resolveSupportedProofreaderLangCode(
            text = trimmed,
            speechLanguageCode = speechLanguageCode
        ) ?: return@withContext PolishResult.Unavailable(
            "AI Core Post-Processing skipped for this script (original transcript kept)."
        )

        var client: Proofreader? = null
        try {
            client = createProofreader(mapToProofreaderLanguage(resolvedLangCode))
            val status = AiCoreSpeechEngine.mapFeatureStatus(client.checkFeatureStatus().await())
            if (status != AiCoreCapabilityStatus.AVAILABLE) {
                return@withContext PolishResult.Unavailable(
                    when (status) {
                        AiCoreCapabilityStatus.DOWNLOADABLE -> "Download AI Core Proofreader in Settings or Models first."
                        AiCoreCapabilityStatus.DOWNLOADING -> "AI Core Proofreader is still downloading."
                        else -> "AI Core Post-Processing requires a Gemini Nano supported device."
                    }
                )
            }
            val request = ProofreadingRequest.builder(trimmed).build()
            val result = client.runInference(request).await()
            val candidates = result.results
                .mapNotNull { it.text?.trim() }
                .filter { it.isNotBlank() }

            val evaluation = MinimalDiffPostProcessor.selectBestMinimalCandidate(
                source = trimmed,
                candidates = candidates,
                strictness = strictness,
                protectedTerms = protectedTerms
            )

            PolishResult.Success(
                text = evaluation.finalText,
                transform = TextPolishTransform.PROOFREAD,
                diffSummary = evaluation.diffSummary,
                wasGuardrailFallback = evaluation.wasGuardrailFallback
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Minimal-diff proofread inference failed: ${t.message}")
            PolishResult.Unavailable(t.message ?: "AI Core Proofreading unavailable")
        } finally {
            runCatching { client?.close() }
        }
    }

    suspend fun proofread(
        input: String,
        speechLanguageCode: String = SpeechLanguageCatalog.AUTO,
        strictness: PostProcessingStrictness = PostProcessingStrictness.STRICT,
        protectedTerms: List<String> = emptyList()
    ): PolishResult = postProcessMinimal(
        input = input,
        speechLanguageCode = speechLanguageCode,
        strictness = strictness,
        protectedTerms = protectedTerms
    )

    suspend fun rewrite(input: String, transform: TextPolishTransform): PolishResult =
        withContext(Dispatchers.IO) {
            if (input.isBlank()) return@withContext PolishResult.Unavailable("Nothing to rewrite")
            val outputType = when (transform) {
                TextPolishTransform.SHORTEN -> RewriterOptions.OutputType.SHORTEN
                TextPolishTransform.PROFESSIONAL -> RewriterOptions.OutputType.PROFESSIONAL
                TextPolishTransform.FRIENDLY -> RewriterOptions.OutputType.FRIENDLY
                TextPolishTransform.ELABORATE -> RewriterOptions.OutputType.ELABORATE
                else -> return@withContext proofread(input)
            }
            var client: Rewriter? = null
            try {
                client = createRewriter(outputType)
                val status = AiCoreSpeechEngine.mapFeatureStatus(client.checkFeatureStatus().await())
                if (status != AiCoreCapabilityStatus.AVAILABLE) {
                    return@withContext PolishResult.Unavailable(
                        when (status) {
                            AiCoreCapabilityStatus.DOWNLOADABLE -> "Download AI Core Tone Rewriter in Models first."
                            AiCoreCapabilityStatus.DOWNLOADING -> "AI Core Tone Rewriter is still downloading."
                            else -> "AI Core Tone Rewriting requires a Gemini Nano supported device."
                        }
                    )
                }
                val request = RewritingRequest.builder(input).build()
                val result = client.runInference(request).await()
                val best = result.results.firstOrNull()?.text?.trim()
                if (!best.isNullOrBlank()) {
                    PolishResult.Success(best, transform)
                } else {
                    PolishResult.Success(input, transform)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Rewrite inference failed: ${t.message}")
                PolishResult.Unavailable(t.message ?: "AI Core Rewriting unavailable")
            } finally {
                runCatching { client?.close() }
            }
        }

    companion object {
        private const val TAG = "AiCoreTextPolishService"
    }
}
