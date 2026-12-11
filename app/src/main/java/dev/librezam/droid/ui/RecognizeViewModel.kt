package dev.librezam.droid.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import dev.librezam.core.HistorySort
import dev.librezam.core.SortField
import dev.librezam.core.Track
import dev.librezam.core.removeHistory
import dev.librezam.droid.LibrezamApp
import dev.librezam.droid.recognition.Phase
import dev.librezam.droid.recognition.RecognitionService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class RecognizeViewModel(app: Application) : AndroidViewModel(app) {
    private val appRef = app as LibrezamApp
    private val store = appRef.store
    private val recognition = appRef.recognition

    val data = store.data
    val phase: StateFlow<Phase> = recognition.phase
    val uiStart: StateFlow<Boolean> = recognition.uiStart

    private val _sort = MutableStateFlow(HistorySort.initial)
    val sort: StateFlow<HistorySort> = _sort.asStateFlow()

    fun listen() {
        val context = getApplication<Application>()
        try {
            RecognitionService.start(context)
        } catch (_: IllegalStateException) {
            recognition.start()
        } catch (_: SecurityException) {
            recognition.start()
        }
    }

    fun onPermissionDenied() {
        recognition.reportPermissionDenied()
    }

    fun consumeUiStart() {
        recognition.consumeUiStart()
    }

    fun show(track: Track) {
        recognition.show(track)
    }

    fun remove(track: Track) {
        store.update { current -> current.copy(histories = removeHistory(current.histories, track)) }
    }

    fun toggleSort(field: SortField) {
        _sort.value = _sort.value.toggle(field)
    }
}
