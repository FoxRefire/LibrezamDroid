package dev.librezam.droid.recognition

import android.content.Context
import dev.librezam.core.Backends
import dev.librezam.droid.R

internal fun Context.listeningStatus(phase: Phase.Listening): String =
    if (phase.backend == null) {
        getString(R.string.listening)
    } else {
        getString(R.string.querying_with, Backends.label(phase.backend))
    }

internal fun Context.recognitionFailure(reason: FailReason): String = when (reason) {
    FailReason.Microphone -> getString(R.string.mic_failed)
    FailReason.Empty -> getString(R.string.no_audio_recorded)
    FailReason.Native -> getString(R.string.native_failed)
    FailReason.NotRecognized -> getString(R.string.song_not_recognized)
}
