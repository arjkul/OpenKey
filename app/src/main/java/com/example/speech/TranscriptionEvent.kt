package com.example.speech

sealed interface TranscriptionEvent {
    data object Preparing : TranscriptionEvent
    data class Listening(val engineBadge: String) : TranscriptionEvent
    data class Amplitude(val level: Float) : TranscriptionEvent
    data class Partial(val text: String) : TranscriptionEvent
    data class Final(val text: String, val engineUsed: String) : TranscriptionEvent
    data class InfoNotice(val message: String) : TranscriptionEvent
    data class Error(val message: String) : TranscriptionEvent
}

enum class AiCoreCapabilityStatus {
    CHECKING,
    AVAILABLE,
    DOWNLOADABLE,
    DOWNLOADING,
    UNAVAILABLE
}

sealed interface AiCoreDownloadProgress {
    data object Started : AiCoreDownloadProgress
    data class Progress(val bytesDownloaded: Long) : AiCoreDownloadProgress
    data object Completed : AiCoreDownloadProgress
    data class Failed(val message: String) : AiCoreDownloadProgress
}
