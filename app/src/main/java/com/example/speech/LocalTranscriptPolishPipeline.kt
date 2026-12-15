package com.example.speech

import com.example.data.local.DictionaryRuleEntity
import com.example.data.model.TextPolishTransform
import com.example.data.preferences.KeyboardPreferences
import com.example.data.repository.HandyKeyRepository

data class PolishedTranscript(
    val rawText: String,
    val finalText: String,
    val transform: TextPolishTransform,
    val postProcessNotice: String? = null
)

class LocalTranscriptPolishPipeline(
    private val repository: HandyKeyRepository,
    private val aiCorePolishService: AiCoreTextPolishService
) {
    suspend fun process(
        rawText: String,
        preferences: KeyboardPreferences
    ): PolishedTranscript {
        val trimmedRaw = rawText.trim()
        if (trimmedRaw.isEmpty()) {
            return PolishedTranscript(trimmedRaw, "", TextPolishTransform.NONE)
        }

        val rules = repository.getEnabledDictionaryRules()
        var current = trimmedRaw
        var appliedTransform = TextPolishTransform.NONE
        var postProcessNotice: String? = null

        if (preferences.removeFillerWords) {
            val cleaned = cleanSpeechDisfluencies(current)
            if (cleaned != current) {
                current = cleaned
                appliedTransform = TextPolishTransform.CLEANED
            }
        }

        if (rules.isNotEmpty()) {
            val replaced = applyDictionaryRules(current, rules)
            if (replaced != current) {
                current = replaced
                if (appliedTransform == TextPolishTransform.NONE) {
                    appliedTransform = TextPolishTransform.CLEANED
                }
            }
        }

        val normalized = normalizeCasingAndPunctuation(current)
        if (normalized != current) {
            current = normalized
            if (appliedTransform == TextPolishTransform.NONE) {
                appliedTransform = TextPolishTransform.CLEANED
            }
        }

        if (preferences.autoProofreadWithAiCore) {
            val protectedTerms = rules
                .filter { it.isEnabled && it.replacementText.isNotBlank() }
                .map { it.replacementText.trim() }
                .distinct()

            when (
                val proofreadResult = aiCorePolishService.postProcessMinimal(
                    input = current,
                    speechLanguageCode = preferences.speechLanguageCode,
                    strictness = preferences.postProcessingStrictness,
                    protectedTerms = protectedTerms
                )
            ) {
                is PolishResult.Success -> {
                    val didChange = proofreadResult.text != current
                    if (didChange) {
                        current = proofreadResult.text
                        appliedTransform = TextPolishTransform.PROOFREAD
                        postProcessNotice = proofreadResult.diffSummary?.let { "AI Core · $it" }
                    } else if (proofreadResult.wasGuardrailFallback) {
                        postProcessNotice = proofreadResult.diffSummary
                    }
                }
                is PolishResult.Unavailable -> Unit
            }
        }

        return PolishedTranscript(
            rawText = trimmedRaw,
            finalText = current,
            transform = appliedTransform,
            postProcessNotice = postProcessNotice
        )
    }

    companion object {
        private val FILLER_REGEX = Regex(
            pattern = "(?i)(?:^|(?<=\\s))(?:um+|uh+|uhm+|er+|erm+|ah+|hmm+)(?:[,.])?(?=\\s|$)"
        )
        private val DUPLICATE_WORD_REGEX = Regex("(?i)\\b([a-z]{2,})\\s+\\1\\b")
        private val MULTI_SPACE_REGEX = Regex("\\s{2,}")
        private val SPACE_BEFORE_PUNCT_REGEX = Regex("\\s+([,.!?;:])")

        fun cleanSpeechDisfluencies(input: String): String {
            var text = FILLER_REGEX.replace(input, " ")
            text = DUPLICATE_WORD_REGEX.replace(text, "$1")
            text = SPACE_BEFORE_PUNCT_REGEX.replace(text, "$1")
            text = MULTI_SPACE_REGEX.replace(text, " ").trim()
            return text.trimStart(',', ' ')
        }

        fun applyDictionaryRules(
            input: String,
            rules: List<DictionaryRuleEntity>
        ): String {
            var text = input
            val sorted = rules
                .filter { it.isEnabled && it.spokenTrigger.isNotBlank() }
                .sortedByDescending { it.spokenTrigger.length }
            for (rule in sorted) {
                val escaped = Regex.escape(rule.spokenTrigger.trim())
                val pattern = Regex("(?i)(?<!\\w)$escaped(?!\\w)")
                text = pattern.replace(text) { rule.replacementText }
            }
            return text
        }

        fun normalizeCasingAndPunctuation(input: String): String {
            val cleaned = MULTI_SPACE_REGEX.replace(
                SPACE_BEFORE_PUNCT_REGEX.replace(input.trim(), "$1"),
                " "
            )
            if (cleaned.isEmpty()) return cleaned
            val chars = cleaned.toCharArray()
            var capitalizeNext = true
            var pendingSentenceBreak = false
            for (i in chars.indices) {
                val ch = chars[i]
                if (capitalizeNext && ch.isLetter()) {
                    chars[i] = ch.uppercaseChar()
                    capitalizeNext = false
                    pendingSentenceBreak = false
                } else if (ch == '.' || ch == '!' || ch == '?') {
                    pendingSentenceBreak = true
                } else if (ch.isWhitespace()) {
                    if (pendingSentenceBreak) {
                        capitalizeNext = true
                        pendingSentenceBreak = false
                    }
                } else {
                    capitalizeNext = false
                    pendingSentenceBreak = false
                }
            }
            return String(chars)
        }
    }
}
