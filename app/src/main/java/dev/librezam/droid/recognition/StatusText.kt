package dev.librezam.droid.recognition

import android.content.Context
import dev.librezam.core.Backends
import dev.librezam.droid.R

internal fun Context.listeningStatus(phase: Phase.Listening): String =
    when {
        phase.backend != null -> getString(R.string.querying_with, Backends.label(phase.backend))
        phase.source == RecognitionSource.File -> getString(R.string.recognizing_from_file)
        else -> getString(R.string.listening)
    }

internal fun Context.recognitionFailure(
    reason: FailReason,
    source: RecognitionSource = RecognitionSource.Microphone,
): String = when (reason) {
    FailReason.Microphone -> getString(R.string.mic_failed)
    FailReason.Empty -> getString(R.string.no_audio_recorded)
    FailReason.Native -> getString(R.string.native_failed)
    FailReason.NotRecognized -> if (source == RecognitionSource.File) {
        getString(R.string.song_not_recognized_from_file)
    } else {
        getString(R.string.song_not_recognized)
    }
    FailReason.FileRead -> getString(R.string.file_read_failed)
    FailReason.FileEmpty -> getString(R.string.file_empty)
}
