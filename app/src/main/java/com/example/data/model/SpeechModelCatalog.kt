package com.example.data.model

import java.util.Locale

enum class SpeechEngineType {
    AICORE_ADVANCED,
    AICORE_BASIC,
    SHERPA_ONNX,
    LOCAL_VOSK,
    ANDROID_ON_DEVICE
}

enum class SherpaModelArchitecture {
    COHERE_TRANSCRIBE,
    NEMO_TRANSDUCER,
    MOONSHINE,
    WHISPER,
    SENSE_VOICE
}

enum class DictationTriggerMode {
    TAP_TO_TOGGLE,
    HOLD_TO_TALK
}

enum class DefaultKeyboardView {
    SMART_CONTEXT,
    VOICE_FIRST,
    QWERTY_FIRST
}

enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class KeyboardPanelMode {
    VOICE,
    QWERTY,
    SYMBOLS,
    NUMERIC,
    HISTORY,
    POLISH
}

enum class TextPolishTransform(val label: String) {
    NONE("Raw"),
    CLEANED("Cleaned"),
    PROOFREAD("Proofread"),
    SHORTEN("Shorten"),
    PROFESSIONAL("Formal"),
    FRIENDLY("Friendly"),
    ELABORATE("Expand")
}

enum class DictionaryRuleType(val label: String) {
    WORD_CORRECTION("Word Fix"),
    VOICE_SNIPPET("Voice Snippet")
}

data class ModelFileSpec(
    val fileName: String,
    val url: String
)

data class SpeechModelSpec(
    val id: String,
    val displayName: String,
    val shortBadge: String,
    val subtitle: String,
    val engineType: SpeechEngineType,
    val languageCode: String,
    val languageLabel: String,
    val sizeMb: Int,
    val downloadUrl: String? = null,
    val downloadFiles: List<ModelFileSpec> = emptyList(),
    val sherpaArchitecture: SherpaModelArchitecture? = null,
    val huggingFaceRepo: String? = null,
    val isSystemManaged: Boolean = false
) {
    fun toLocale(): Locale = Locale.forLanguageTag(languageCode)
    fun shortLangCode(): String = languageCode.substringBefore('-').lowercase(Locale.US)
}

object SpeechModelCatalog {
    const val MODEL_AICORE_ADVANCED_EN = "aicore_genai_speech_advanced_en"
    const val MODEL_AICORE_BASIC_EN = "aicore_genai_speech_basic_en"
    const val MODEL_ANDROID_FALLBACK_EN = "android_on_device_speech_en"

    // Hugging Face Sherpa-ONNX models (official k2-fsa / csukuangfj exports)
    const val MODEL_HF_WHISPER_TINY_EN = "hf_whisper_tiny_en_int8"
    const val MODEL_HF_MOONSHINE_TINY_EN = "hf_moonshine_tiny_en_int8"
    const val MODEL_HF_SENSE_VOICE_SMALL = "hf_sense_voice_small_int8"
    const val MODEL_HF_PARAKEET_TDT_V3 = "hf_parakeet_tdt_06b_v3_int8"
    const val MODEL_HF_COHERE_14_LANG_INT8 = "hf_cohere_transcribe_14_lang_int8"

    // Vosk models
    const val MODEL_VOSK_EN_US = "vosk_small_en_us_015"
    const val MODEL_VOSK_EN_IN = "vosk_small_en_in_04"
    const val MODEL_VOSK_ES = "vosk_small_es_042"
    const val MODEL_VOSK_FR = "vosk_small_fr_022"
    const val MODEL_VOSK_DE = "vosk_small_de_015"
    const val MODEL_VOSK_JA = "vosk_small_ja_022"
    const val MODEL_VOSK_PT = "vosk_small_pt_03"

    private fun hfFiles(repo: String, vararg files: String): List<ModelFileSpec> =
        files.map { file ->
            ModelFileSpec(
                fileName = file,
                url = "https://huggingface.co/$repo/resolve/main/$file"
            )
        }

    val allModels: List<SpeechModelSpec> = listOf(
        // Google AI Core
        SpeechModelSpec(
            id = MODEL_AICORE_ADVANCED_EN,
            displayName = "AI Core GenAI Speech (Advanced)",
            shortBadge = "AICORE",
            subtitle = "Gemini Nano on-device via Android AI Core · High accuracy, context-aware",
            engineType = SpeechEngineType.AICORE_ADVANCED,
            languageCode = "en-US",
            languageLabel = "English (US)",
            sizeMb = 0,
            isSystemManaged = true
        ),
        SpeechModelSpec(
            id = MODEL_AICORE_BASIC_EN,
            displayName = "AI Core On-Device Speech (Basic)",
            shortBadge = "MLKIT",
            subtitle = "System-managed lightweight streaming acoustic engine via ML Kit",
            engineType = SpeechEngineType.AICORE_BASIC,
            languageCode = "en-US",
            languageLabel = "English (US)",
            sizeMb = 0,
            isSystemManaged = true
        ),

        // Hugging Face SOTA ONNX Models (official k2-fsa Sherpa-ONNX exports)
        SpeechModelSpec(
            id = MODEL_HF_WHISPER_TINY_EN,
            displayName = "OpenAI Whisper Tiny EN · Int8",
            shortBadge = "WHISPER",
            subtitle = "Hugging Face · Fast verified English ASR · Best quick test on phones & emulators",
            engineType = SpeechEngineType.SHERPA_ONNX,
            languageCode = "en-US",
            languageLabel = "English",
            sizeMb = 42,
            sherpaArchitecture = SherpaModelArchitecture.WHISPER,
            huggingFaceRepo = "csukuangfj/sherpa-onnx-whisper-tiny.en",
            downloadFiles = hfFiles(
                "csukuangfj/sherpa-onnx-whisper-tiny.en",
                "tiny.en-encoder.int8.onnx",
                "tiny.en-decoder.int8.onnx",
                "tiny.en-tokens.txt"
            )
        ),
        SpeechModelSpec(
            id = MODEL_HF_MOONSHINE_TINY_EN,
            displayName = "Moonshine Tiny EN · Int8",
            shortBadge = "MOON",
            subtitle = "Hugging Face · Ultra-fast edge transformer built specifically for mobile CPUs",
            engineType = SpeechEngineType.SHERPA_ONNX,
            languageCode = "en-US",
            languageLabel = "English",
            sizeMb = 50,
            sherpaArchitecture = SherpaModelArchitecture.MOONSHINE,
            huggingFaceRepo = "csukuangfj/sherpa-onnx-moonshine-tiny-en-int8",
            downloadFiles = hfFiles(
                "csukuangfj/sherpa-onnx-moonshine-tiny-en-int8",
                "preprocess.onnx",
                "encode.int8.onnx",
                "uncached_decode.int8.onnx",
                "cached_decode.int8.onnx",
                "tokens.txt"
            )
        ),
        SpeechModelSpec(
            id = MODEL_HF_SENSE_VOICE_SMALL,
            displayName = "SenseVoice Small · Int8",
            shortBadge = "SENSE",
            subtitle = "Hugging Face · Blazing-fast multilingual ASR (EN, ZH, JA, KO, YUE) with punctuation",
            engineType = SpeechEngineType.SHERPA_ONNX,
            languageCode = "en-US",
            languageLabel = "Auto (EN/ZH/JA/KO)",
            sizeMb = 230,
            sherpaArchitecture = SherpaModelArchitecture.SENSE_VOICE,
            huggingFaceRepo = "csukuangfj/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2025-09-09",
            downloadFiles = hfFiles(
                "csukuangfj/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2025-09-09",
                "model.int8.onnx",
                "tokens.txt"
            )
        ),
        SpeechModelSpec(
            id = MODEL_HF_PARAKEET_TDT_V3,
            displayName = "NVIDIA Parakeet TDT 0.6B v3 · Int8",
            shortBadge = "PARAKEET",
            subtitle = "Hugging Face · Handy's #1 SOTA multilingual European NeMo FastConformer TDT",
            engineType = SpeechEngineType.SHERPA_ONNX,
            languageCode = "en-US",
            languageLabel = "25 EU Languages",
            sizeMb = 640,
            sherpaArchitecture = SherpaModelArchitecture.NEMO_TRANSDUCER,
            huggingFaceRepo = "csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8",
            downloadFiles = hfFiles(
                "csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8",
                "encoder.int8.onnx",
                "decoder.int8.onnx",
                "joiner.int8.onnx",
                "tokens.txt"
            )
        ),
        SpeechModelSpec(
            id = MODEL_HF_COHERE_14_LANG_INT8,
            displayName = "Cohere Transcribe 14-Lang · Int8",
            shortBadge = "COHERE",
            subtitle = "Hugging Face · Official k2-fsa Cohere Transcribe export with punctuation & ITN",
            engineType = SpeechEngineType.SHERPA_ONNX,
            languageCode = "en-US",
            languageLabel = "14 Languages (EN)",
            sizeMb = 1650,
            sherpaArchitecture = SherpaModelArchitecture.COHERE_TRANSCRIBE,
            huggingFaceRepo = "csukuangfj2/sherpa-onnx-cohere-transcribe-14-lang-int8-2026-04-01",
            downloadFiles = hfFiles(
                "csukuangfj2/sherpa-onnx-cohere-transcribe-14-lang-int8-2026-04-01",
                "encoder.int8.onnx",
                "decoder.int8.onnx",
                "tokens.txt"
            )
        ),

        // Vosk Compact Streaming Models
        SpeechModelSpec(
            id = MODEL_VOSK_EN_US,
            displayName = "Vosk English US · Compact",
            shortBadge = "VOSK-EN",
            subtitle = "Lightweight Kaldi streaming acoustic model · Real-time partial words",
            engineType = SpeechEngineType.LOCAL_VOSK,
            languageCode = "en-US",
            languageLabel = "English (US)",
            sizeMb = 40,
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"
        ),
        SpeechModelSpec(
            id = MODEL_VOSK_EN_IN,
            displayName = "Vosk English India · Compact",
            shortBadge = "VOSK-IN",
            subtitle = "Lightweight streaming model tuned for Indian English accents",
            engineType = SpeechEngineType.LOCAL_VOSK,
            languageCode = "en-IN",
            languageLabel = "English (IN)",
            sizeMb = 36,
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-small-en-in-0.4.zip"
        ),
        SpeechModelSpec(
            id = MODEL_VOSK_ES,
            displayName = "Vosk Spanish · Compact",
            shortBadge = "VOSK-ES",
            subtitle = "Offline streaming Spanish speech recognition model",
            engineType = SpeechEngineType.LOCAL_VOSK,
            languageCode = "es-ES",
            languageLabel = "Spanish",
            sizeMb = 39,
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip"
        ),
        SpeechModelSpec(
            id = MODEL_VOSK_FR,
            displayName = "Vosk French · Compact",
            shortBadge = "VOSK-FR",
            subtitle = "Offline streaming French speech recognition model",
            engineType = SpeechEngineType.LOCAL_VOSK,
            languageCode = "fr-FR",
            languageLabel = "French",
            sizeMb = 41,
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-small-fr-0.22.zip"
        ),
        SpeechModelSpec(
            id = MODEL_VOSK_DE,
            displayName = "Vosk German · Compact",
            shortBadge = "VOSK-DE",
            subtitle = "Offline streaming German speech recognition model",
            engineType = SpeechEngineType.LOCAL_VOSK,
            languageCode = "de-DE",
            languageLabel = "German",
            sizeMb = 45,
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-small-de-0.15.zip"
        ),
        SpeechModelSpec(
            id = MODEL_VOSK_JA,
            displayName = "Vosk Japanese · Compact",
            shortBadge = "VOSK-JA",
            subtitle = "Offline streaming Japanese speech recognition model",
            engineType = SpeechEngineType.LOCAL_VOSK,
            languageCode = "ja-JP",
            languageLabel = "Japanese",
            sizeMb = 48,
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-small-ja-0.22.zip"
        ),
        SpeechModelSpec(
            id = MODEL_VOSK_PT,
            displayName = "Vosk Portuguese · Compact",
            shortBadge = "VOSK-PT",
            subtitle = "Offline streaming Portuguese speech recognition model",
            engineType = SpeechEngineType.LOCAL_VOSK,
            languageCode = "pt-BR",
            languageLabel = "Portuguese",
            sizeMb = 31,
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-small-pt-0.3.zip"
        ),

        // Built-in Android Device Speech Fallback
        SpeechModelSpec(
            id = MODEL_ANDROID_FALLBACK_EN,
            displayName = "Android Device Speech (Fallback)",
            shortBadge = "SYS",
            subtitle = "Uses built-in Android on-device recognizer when AI Core is unavailable",
            engineType = SpeechEngineType.ANDROID_ON_DEVICE,
            languageCode = "en-US",
            languageLabel = "System Default",
            sizeMb = 0,
            isSystemManaged = true
        )
    )

    fun findById(id: String, customSpecs: List<SpeechModelSpec> = emptyList()): SpeechModelSpec =
        allModels.firstOrNull { it.id == id }
            ?: customSpecs.firstOrNull { it.id == id }
            ?: allModels.first()
}
