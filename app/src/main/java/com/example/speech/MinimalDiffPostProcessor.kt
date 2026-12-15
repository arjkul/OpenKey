package com.example.speech

import com.example.data.model.PostProcessingStrictness
import com.example.data.model.SpeechLanguageCatalog
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Outcome of validating AI Core post-processed candidate(s) against the spoken transcript.
 */
data class MinimalDiffEvaluation(
    val finalText: String,
    val acceptedAiEdit: Boolean,
    val wasGuardrailFallback: Boolean,
    val wordEdits: Int,
    val wordChangeRatio: Double,
    val diffSummary: String
)

/**
 * Handy-inspired minimal-diff guardrail for on-device Android AI Core post-processing.
 *
 * Ensures that AI Core fixes punctuation, capitalization, spacing, and obvious ASR typos
 * without rewriting, expanding, summarizing, altering numbers, or overriding the user's
 * custom Personal Dictionary terms.
 */
object MinimalDiffPostProcessor {

    private val SUPPORTED_PROOFREAD_LANG_CODES = setOf("en", "es", "fr", "de", "it", "ja", "ko")
    private val WORD_TOKEN_REGEX = Regex("[\\p{L}\\p{N}]+(?:'[\\p{L}\\p{N}]+)?")
    private val NUMBER_TOKEN_REGEX = Regex("\\d+(?:[.,:]\\d+)*")
    private val MULTI_SPACE_REGEX = Regex("\\s{2,}")
    private val CONVERSATIONAL_PREFIXES = listOf(
        "here is the corrected",
        "here's the corrected",
        "corrected text:",
        "proofread text:",
        "revised text:",
        "sure, here",
        "certainly, here"
    )

    /**
     * Resolves a supported two-letter proofreader language code (`en`, `es`, `fr`, `de`, `it`,
     * `ja`, `ko`) for the given [speechLanguageCode] and [text], or returns `null` when the
     * transcript is in an unsupported language/script (such as Hindi/Devanagari) so AI Core
     * never corrupts or translates it.
     */
    fun resolveSupportedProofreaderLangCode(
        text: String,
        speechLanguageCode: String
    ): String? {
        if (text.isBlank()) return null

        val normalizedCode = speechLanguageCode
            .substringBefore('-')
            .lowercase(Locale.US)
            .trim()

        // If user explicitly picked a non-supported language (e.g., hi, mr, bn, ta, te, gu, ar, zh, ru)
        if (normalizedCode.isNotEmpty() &&
            normalizedCode != SpeechLanguageCatalog.AUTO &&
            normalizedCode !in SUPPORTED_PROOFREAD_LANG_CODES
        ) {
            return null
        }

        // Inspect actual script characters in the transcript
        var hasUnsupportedScript = false
        var hasHiraganaOrKatakana = false
        var hasHangul = false
        var hasCjkIdeograph = false
        var hasLatin = false

        for (ch in text) {
            val block = Character.UnicodeBlock.of(ch)
            when {
                ch in '\u0900'..'\u097F' || // Devanagari (Hindi/Marathi)
                    ch in '\u0980'..'\u09FF' || // Bengali
                    ch in '\u0A00'..'\u0A7F' || // Gurmukhi (Punjabi)
                    ch in '\u0A80'..'\u0AFF' || // Gujarati
                    ch in '\u0B80'..'\u0BFF' || // Tamil
                    ch in '\u0C00'..'\u0C7F' || // Telugu
                    ch in '\u0600'..'\u06FF' || // Arabic / Urdu
                    ch in '\u0400'..'\u04FF' -> { // Cyrillic
                    hasUnsupportedScript = true
                }
                block == Character.UnicodeBlock.HIRAGANA ||
                    block == Character.UnicodeBlock.KATAKANA -> {
                    hasHiraganaOrKatakana = true
                }
                block == Character.UnicodeBlock.HANGUL_SYLLABLES ||
                    block == Character.UnicodeBlock.HANGUL_JAMO -> {
                    hasHangul = true
                }
                block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS -> {
                    hasCjkIdeograph = true
                }
                ch in 'A'..'Z' || ch in 'a'..'z' -> {
                    hasLatin = true
                }
            }
        }

        if (hasUnsupportedScript) return null

        return when {
            normalizedCode in SUPPORTED_PROOFREAD_LANG_CODES -> normalizedCode
            hasHiraganaOrKatakana -> "ja"
            hasHangul -> "ko"
            hasCjkIdeograph && !hasHiraganaOrKatakana && !hasLatin -> null // Pure Chinese not supported by Proofreader
            else -> "en"
        }
    }

    /**
     * Evaluates ranked [candidates] returned by AI Core Proofreader and picks the highest-ranked
     * candidate that satisfies the minimal-diff budget for [strictness].
     *
     * If every candidate drifts too far, alters numbers, drops protected dictionary terms, or
     * contains conversational boilerplate, falls back cleanly to [source].
     */
    fun selectBestMinimalCandidate(
        source: String,
        candidates: List<String>,
        strictness: PostProcessingStrictness = PostProcessingStrictness.STRICT,
        protectedTerms: List<String> = emptyList()
    ): MinimalDiffEvaluation {
        val cleanSource = source.trim()
        if (cleanSource.isEmpty() || candidates.isEmpty()) {
            return MinimalDiffEvaluation(
                finalText = cleanSource,
                acceptedAiEdit = false,
                wasGuardrailFallback = false,
                wordEdits = 0,
                wordChangeRatio = 0.0,
                diffSummary = "No changes needed"
            )
        }

        val sourceTokens = tokenizeWords(cleanSource)
        val sourceNumbers = extractNumbers(cleanSource)
        val activeProtectedTerms = protectedTerms
            .map { it.trim() }
            .filter { it.length >= 2 && containsTermIgnoreCase(cleanSource, it) }
            .sortedByDescending { it.length }

        var sawNonEmptyCandidate = false

        for (rawCandidate in candidates) {
            val cleaned = sanitizeCandidate(cleanSource, rawCandidate)
            if (cleaned.isBlank()) continue
            sawNonEmptyCandidate = true

            if (hasConversationalDrift(cleaned)) continue
            if (!passesLengthBudget(cleanSource, cleaned, sourceTokens.size, strictness)) continue
            if (!preservesNumbers(sourceNumbers, cleaned)) continue

            // Restore exact casing for protected Personal Dictionary terms if AI Core altered casing
            val protectedCandidate = restoreProtectedTermsCasing(cleaned, activeProtectedTerms)
            if (!preservesAllProtectedTerms(protectedCandidate, activeProtectedTerms)) continue

            val candidateTokens = tokenizeWords(protectedCandidate)
            val wordEdits = computeLevenshteinDistance(sourceTokens, candidateTokens)
            val wordCount = max(sourceTokens.size, 1)
            val ratio = wordEdits.toDouble() / wordCount.toDouble()

            val passesWordBudget = if (sourceTokens.size <= 4) {
                wordEdits <= strictness.maxShortUtteranceWordEdits
            } else {
                ratio <= strictness.maxWordEditRatio
            }

            if (!passesWordBudget) continue

            val didChange = protectedCandidate != cleanSource
            val summary = when {
                !didChange -> "No changes needed"
                wordEdits == 0 -> "Punctuation & casing"
                wordEdits == 1 -> "1 word refined"
                else -> "$wordEdits words refined"
            }

            return MinimalDiffEvaluation(
                finalText = protectedCandidate,
                acceptedAiEdit = didChange,
                wasGuardrailFallback = false,
                wordEdits = wordEdits,
                wordChangeRatio = ratio,
                diffSummary = summary
            )
        }

        return MinimalDiffEvaluation(
            finalText = cleanSource,
            acceptedAiEdit = false,
            wasGuardrailFallback = sawNonEmptyCandidate,
            wordEdits = 0,
            wordChangeRatio = 0.0,
            diffSummary = if (sawNonEmptyCandidate) {
                "Kept original (minimal-diff guard)"
            } else {
                "No changes needed"
            }
        )
    }

    private fun sanitizeCandidate(source: String, rawCandidate: String): String {
        var text = rawCandidate.trim()
        if (text.isEmpty()) return ""

        // Strip accidental wrapping quotes added by a model if the source wasn't quoted
        val sourceQuoted = (source.startsWith("\"") && source.endsWith("\"")) ||
            (source.startsWith("'") && source.endsWith("'"))
        if (!sourceQuoted && text.length >= 2) {
            if ((text.startsWith("\"") && text.endsWith("\"")) ||
                (text.startsWith("'") && text.endsWith("'"))
            ) {
                text = text.substring(1, text.length - 1).trim()
            }
        }

        // Collapse stray newlines if the spoken transcript was single-line
        if (!source.contains('\n') && text.contains('\n')) {
            val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.size > 2) return "" // Reject multi-paragraph expansion
            text = lines.joinToString(" ")
        }

        return MULTI_SPACE_REGEX.replace(text, " ").trim()
    }

    private fun hasConversationalDrift(candidate: String): Boolean {
        val lower = candidate.lowercase(Locale.US)
        return CONVERSATIONAL_PREFIXES.any { lower.startsWith(it) }
    }

    private fun passesLengthBudget(
        source: String,
        candidate: String,
        sourceWordCount: Int,
        strictness: PostProcessingStrictness
    ): Boolean {
        if (source.isEmpty()) return false
        // Very short utterances (e.g. "hi" -> "Hi." or "im ok" -> "I'm okay.") have large relative char shifts
        if (sourceWordCount <= 3) {
            return candidate.length <= source.length + 14 &&
                candidate.length >= max(1, source.length - 6)
        }
        val ratio = candidate.length.toDouble() / source.length.toDouble()
        return ratio in strictness.minLengthRatio..strictness.maxLengthRatio
    }

    private fun extractNumbers(text: String): List<String> =
        NUMBER_TOKEN_REGEX.findAll(text).map { it.value }.toList()

    private fun preservesNumbers(sourceNumbers: List<String>, candidate: String): Boolean {
        if (sourceNumbers.isEmpty()) return true
        val candidateNumbers = extractNumbers(candidate).toMutableList()
        for (num in sourceNumbers) {
            val normalizedNum = num.replace(",", "")
            val matchIdx = candidateNumbers.indexOfFirst { it.replace(",", "") == normalizedNum }
            if (matchIdx < 0) return false
            candidateNumbers.removeAt(matchIdx)
        }
        return true
    }

    private fun containsTermIgnoreCase(text: String, term: String): Boolean {
        val pattern = Regex("(?i)(?<!\\w)${Regex.escape(term)}(?!\\w)")
        return pattern.containsMatchIn(text)
    }

    private fun restoreProtectedTermsCasing(text: String, protectedTerms: List<String>): String {
        var current = text
        for (term in protectedTerms) {
            val pattern = Regex("(?i)(?<!\\w)${Regex.escape(term)}(?!\\w)")
            current = pattern.replace(current) { term }
        }
        return current
    }

    private fun preservesAllProtectedTerms(candidate: String, protectedTerms: List<String>): Boolean {
        if (protectedTerms.isEmpty()) return true
        return protectedTerms.all { containsTermIgnoreCase(candidate, it) }
    }

    internal fun tokenizeWords(text: String): List<String> =
        WORD_TOKEN_REGEX.findAll(text.lowercase(Locale.US))
            .map { it.value.replace("'", "") }
            .toList()

    internal fun computeLevenshteinDistance(a: List<String>, b: List<String>): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.size
        if (b.isEmpty()) return a.size

        var prev = IntArray(b.size + 1) { it }
        var curr = IntArray(b.size + 1)

        for (i in 1..a.size) {
            curr[0] = i
            val tokenA = a[i - 1]
            for (j in 1..b.size) {
                val cost = if (tokenA == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.size]
    }
}
