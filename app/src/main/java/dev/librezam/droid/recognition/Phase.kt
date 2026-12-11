package dev.librezam.droid.recognition

import dev.librezam.core.FallbackRule
import dev.librezam.core.Track

sealed interface Phase {
    data object Idle : Phase

    data class Listening(
        val elapsedMs: Long,
        val rules: List<FallbackRule>,
        val activeIndex: Int,
        val backend: String?,
    ) : Phase

    data class Match(val track: Track, val fromHistory: Boolean = false) : Phase

    data class Failed(val reason: FailReason, val detail: String?) : Phase
}

internal fun ListenProgress.toPhase(): Phase = when (this) {
    is ListenProgress.Listening -> Phase.Listening(elapsedMs, rules, activeIndex, null)
    is ListenProgress.Querying -> Phase.Listening(elapsedMs, rules, activeIndex, backend)
}
