package dev.librezam.droid.recognition

import dev.librezam.core.FallbackRule
import dev.librezam.core.Track

enum class RecognitionSource {
    Microphone,
    File,
}

sealed interface Phase {
    data object Idle : Phase

    data class Listening(
        val elapsedMs: Long,
        val rules: List<FallbackRule>,
        val activeIndex: Int,
        val backend: String?,
        val source: RecognitionSource = RecognitionSource.Microphone,
        val fileName: String? = null,
    ) : Phase

    data class Match(val track: Track, val fromHistory: Boolean = false) : Phase

    data class Failed(
        val reason: FailReason,
        val detail: String?,
        val source: RecognitionSource = RecognitionSource.Microphone,
    ) : Phase
}

internal fun ListenProgress.toPhase(
    source: RecognitionSource = RecognitionSource.Microphone,
    fileName: String? = null,
): Phase = when (this) {
    is ListenProgress.Listening -> Phase.Listening(elapsedMs, rules, activeIndex, null, source, fileName)
    is ListenProgress.Querying -> Phase.Listening(elapsedMs, rules, activeIndex, backend, source, fileName)
}
