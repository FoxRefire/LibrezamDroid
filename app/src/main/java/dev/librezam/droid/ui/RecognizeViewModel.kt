package dev.librezam.droid.ui

import android.app.Application
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.librezam.core.FallbackRule
import dev.librezam.core.HistorySort
import dev.librezam.core.LibrezamStore
import dev.librezam.core.ShazamLocale
import dev.librezam.core.SortField
import dev.librezam.core.Track
import dev.librezam.core.removeHistory
import dev.librezam.core.upsertHistory
import dev.librezam.droid.LibrezamApp
import dev.librezam.droid.recognition.FailReason
import dev.librezam.droid.recognition.ListenOutcome
import dev.librezam.droid.recognition.ListenProgress
import dev.librezam.droid.recognition.MicrophoneRecognizer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.TimeZone

sealed interface Phase {
    data object Idle : Phase
    data class Listening(
        val elapsedMs: Long,
        val rules: List<FallbackRule>,
        val activeIndex: Int,
        val backend: String?,
    ) : Phase
    data class Match(val track: Track) : Phase
    data class Failed(val reason: FailReason, val detail: String?) : Phase
}

class RecognizeViewModel(app: Application) : AndroidViewModel(app) {
    private val store: LibrezamStore = (app as LibrezamApp).store
    private val recognizer = MicrophoneRecognizer()
    val data = store.data

    private val _phase = MutableStateFlow<Phase>(Phase.Idle)
    val phase: StateFlow<Phase> = _phase.asStateFlow()

    private val _sort = MutableStateFlow(HistorySort.initial)
    val sort: StateFlow<HistorySort> = _sort.asStateFlow()

    private var job: Job? = null

    fun listen() {
        if (job?.isActive == true) return
        if (ContextCompat.checkSelfPermission(getApplication(), Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            _phase.value = Phase.Failed(FailReason.Microphone, null)
            return
        }
        job = viewModelScope.launch {
            val snapshot = store.data.value
            val outcome = recognizer.recognize(
                data = snapshot,
                device = deviceLocale(),
                cacheDir = getApplication<Application>().cacheDir,
                onProgress = { progress -> _phase.value = progress.toPhase() },
            )
            when (outcome) {
                is ListenOutcome.Match -> {
                    val stamped = outcome.track.copy(
                        timestamp = System.currentTimeMillis(),
                    )
                    store.update { current ->
                        current.copy(histories = upsertHistory(current.histories, stamped.copy(clipMs = null)))
                    }
                    _phase.value = Phase.Match(stamped)
                }
                is ListenOutcome.Failed -> _phase.value = Phase.Failed(outcome.reason, outcome.detail)
            }
        }
    }

    fun onPermissionDenied() {
        _phase.value = Phase.Failed(FailReason.Microphone, null)
    }

    fun show(track: Track) {
        if (job?.isActive == true) return
        _phase.value = Phase.Match(track.copy(clipMs = null))
    }

    fun remove(track: Track) {
        store.update { current -> current.copy(histories = removeHistory(current.histories, track)) }
    }

    fun toggleSort(field: SortField) {
        _sort.value = _sort.value.toggle(field)
    }

    private fun deviceLocale(): ShazamLocale {
        val locale = Locale.getDefault()
        return ShazamLocale(
            language = locale.language.ifBlank { "en" },
            country = locale.country.ifBlank { "US" },
            timezone = TimeZone.getDefault().id.ifBlank { "Europe/Paris" },
        )
    }
}

private fun ListenProgress.toPhase(): Phase = when (this) {
    is ListenProgress.Listening -> Phase.Listening(elapsedMs, rules, activeIndex, null)
    is ListenProgress.Querying -> Phase.Listening(elapsedMs, rules, activeIndex, backend)
}
