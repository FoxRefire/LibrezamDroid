package dev.librezam.droid.recognition

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import dev.librezam.core.FallbackRule
import dev.librezam.core.FallbackRules
import dev.librezam.core.LibrezamStore
import dev.librezam.core.ShazamLocale
import dev.librezam.core.Track
import dev.librezam.core.upsertHistory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.TimeZone

enum class StartResult { Started, AlreadyRunning, NeedsPermission }

/**
 * One recognition at a time, shared by the screen, the quick settings tile, and the
 * foreground service. The session outlives the activity so a tile tap can finish
 * after the app leaves the foreground.
 *
 * [arm] reserves the session without opening the microphone. The service calls
 * [launch] only after it is in the foreground, so capture does not start first.
 */
class RecognitionController(
    private val app: Application,
    private val store: LibrezamStore,
) {
    private val recognizer = MicrophoneRecognizer()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _phase = MutableStateFlow<Phase>(Phase.Idle)
    val phase: StateFlow<Phase> = _phase.asStateFlow()

    private val _uiStart = MutableStateFlow(false)
    val uiStart: StateFlow<Boolean> = _uiStart.asStateFlow()

    private val _navigateHome = MutableStateFlow(0)
    val navigateHome: StateFlow<Int> = _navigateHome.asStateFlow()

    var startedAtWall: Long = 0L
        private set

    private var job: Job? = null
    private var armed = false

    val isRunning: Boolean
        get() = job?.isActive == true

    fun arm(): StartResult {
        if (job?.isActive == true) return StartResult.AlreadyRunning
        if (!microphoneGranted()) {
            _phase.value = Phase.Failed(FailReason.Microphone, null)
            return StartResult.NeedsPermission
        }
        armed = true
        startedAtWall = System.currentTimeMillis()
        _phase.value = Phase.Listening(
            elapsedMs = 0,
            rules = currentRules(),
            activeIndex = 0,
            backend = null,
        )
        return StartResult.Started
    }

    fun launch() {
        if (!armed || job?.isActive == true) return
        armed = false
        val running = scope.launch {
            try {
                val outcome = recognizer.recognize(
                    data = store.data.value,
                    device = deviceLocale(),
                    cacheDir = app.cacheDir,
                    onProgress = { progress -> _phase.value = progress.toPhase(RecognitionSource.Microphone) },
                )
                if (!isActive) throw CancellationException()
                when (outcome) {
                    is ListenOutcome.Match -> {
                        val stamped = outcome.track.copy(timestamp = System.currentTimeMillis())
                        store.update { current ->
                            current.copy(histories = upsertHistory(current.histories, stamped.copy(clipMs = null)))
                        }
                        _phase.value = Phase.Match(stamped)
                    }
                    is ListenOutcome.Failed -> _phase.value = Phase.Failed(outcome.reason, outcome.detail)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _phase.value = Phase.Failed(FailReason.Native, error.message)
            }
        }
        job = running
        running.invokeOnCompletion { cause ->
            if (cause is CancellationException && _phase.value is Phase.Listening) {
                _phase.value = Phase.Idle
            }
        }
    }

    fun start(): StartResult {
        val result = arm()
        if (result == StartResult.Started) launch()
        return result
    }

    fun recognizeFile(audio: ByteArray, fileName: String? = null): StartResult {
        if (job?.isActive == true || armed) return StartResult.AlreadyRunning
        startedAtWall = System.currentTimeMillis()
        val rules = currentRules()
        _phase.value = Phase.Listening(
            elapsedMs = 0,
            rules = rules,
            activeIndex = 0,
            backend = null,
            source = RecognitionSource.File,
            fileName = fileName,
        )
        val running = scope.launch {
            try {
                val outcome = recognizer.recognizeFile(
                    audio = audio,
                    data = store.data.value,
                    device = deviceLocale(),
                    cacheDir = app.cacheDir,
                    onProgress = { progress ->
                        _phase.value = progress.toPhase(RecognitionSource.File, fileName)
                    },
                )
                if (!isActive) throw CancellationException()
                when (outcome) {
                    is ListenOutcome.Match -> {
                        val stamped = outcome.track.copy(timestamp = System.currentTimeMillis())
                        store.update { current ->
                            current.copy(histories = upsertHistory(current.histories, stamped.copy(clipMs = null)))
                        }
                        _phase.value = Phase.Match(stamped)
                    }
                    is ListenOutcome.Failed -> {
                        _phase.value = Phase.Failed(outcome.reason, outcome.detail, RecognitionSource.File)
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _phase.value = Phase.Failed(FailReason.Native, error.message, RecognitionSource.File)
            }
        }
        job = running
        running.invokeOnCompletion { cause ->
            if (cause is CancellationException && _phase.value is Phase.Listening) {
                _phase.value = Phase.Idle
            }
        }
        return StartResult.Started
    }

    fun reportFileReadFailed() {
        if (isRunning) return
        _phase.value = Phase.Failed(FailReason.FileRead, null, RecognitionSource.File)
    }

    fun disarm() {
        armed = false
        if (job?.isActive != true && _phase.value is Phase.Listening) {
            _phase.value = Phase.Idle
        }
    }

    fun cancel() {
        armed = false
        val running = job
        if (running == null || !running.isActive) {
            if (_phase.value is Phase.Listening) _phase.value = Phase.Idle
            return
        }
        _phase.value = Phase.Idle
        running.cancel()
    }

    fun reportPermissionDenied() {
        if (isRunning) return
        _phase.value = Phase.Failed(FailReason.Microphone, null)
    }

    fun show(track: Track) {
        if (isRunning) return
        _phase.value = Phase.Match(track.copy(clipMs = null), fromHistory = true)
    }

    fun showFromHistory(timestamp: Long) {
        if (isRunning || timestamp <= 0L) return
        val track = store.data.value.histories.find { it.timestamp == timestamp } ?: return
        _phase.value = Phase.Match(track.copy(clipMs = null), fromHistory = true)
    }

    /**
     * Saves an automatic-recognition hit the way the extension does: refresh the history
     * entry, and return the track only when it is not the same song as the previous one.
     * A manual listen keeps the screen, so this does not replace [phase] while one is active.
     */
    fun saveAutomaticMatch(track: Track): Track? {
        val stamped = track.copy(timestamp = System.currentTimeMillis())
        val previous = store.data.value.histories.lastOrNull()
        val isNew = previous == null || previous.title != stamped.title || previous.artist != stamped.artist
        store.update { current ->
            current.copy(histories = upsertHistory(current.histories, stamped.copy(clipMs = null)))
        }
        val busy = isRunning || armed || _phase.value is Phase.Listening
        if (isNew && !busy) _phase.value = Phase.Match(stamped)
        return if (isNew) stamped else null
    }

    fun armUiStart() {
        _uiStart.value = true
        requestNavigateHome()
    }

    fun consumeUiStart() {
        _uiStart.value = false
    }

    fun requestNavigateHome() {
        _navigateHome.value = _navigateHome.value + 1
    }

    private fun microphoneGranted(): Boolean =
        ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun currentRules(): List<FallbackRule> =
        store.data.value.fallbackRules.sortedBy { it.durationMs }.ifEmpty { FallbackRules.default }

    internal fun deviceLocale(): ShazamLocale {
        val locale = Locale.getDefault()
        return ShazamLocale(
            language = locale.language.ifBlank { "en" },
            country = locale.country.ifBlank { "US" },
            timezone = TimeZone.getDefault().id.ifBlank { "Europe/Paris" },
        )
    }
}
