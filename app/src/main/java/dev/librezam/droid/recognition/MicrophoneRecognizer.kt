package dev.librezam.droid.recognition

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import dev.librezam.core.FallbackRule
import dev.librezam.core.FallbackRules
import dev.librezam.core.LibrezamData
import dev.librezam.core.ShazamLocale
import dev.librezam.core.Track
import dev.librezam.core.parseRecognitionJson
import dev.librezam.core.pcm16LeToWav
import dev.librezam.core.recognitionOptions
import dev.librezam.droid.native.NativeException
import dev.librezam.droid.native.NativeLibrezam
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext

sealed interface ListenProgress {
    val elapsedMs: Long
    val rules: List<FallbackRule>
    val activeIndex: Int

    data class Listening(
        override val elapsedMs: Long,
        override val rules: List<FallbackRule>,
        override val activeIndex: Int,
    ) : ListenProgress

    data class Querying(
        override val elapsedMs: Long,
        override val rules: List<FallbackRule>,
        override val activeIndex: Int,
        val backend: String,
    ) : ListenProgress
}

sealed interface ListenOutcome {
    data class Match(val track: Track) : ListenOutcome
    data class Failed(val reason: FailReason, val detail: String?) : ListenOutcome
}

enum class FailReason { Microphone, Empty, NotRecognized, Native, FileRead, FileEmpty }

sealed interface RecordedClip {
    class Audio(val wav: ByteArray) : RecordedClip
    data object Yielded : RecordedClip
    data object Unavailable : RecordedClip
}

class MicrophoneRecognizer {
    suspend fun recognizeFile(
        audio: ByteArray,
        data: LibrezamData,
        device: ShazamLocale,
        cacheDir: File,
        onProgress: (ListenProgress) -> Unit,
    ): ListenOutcome {
        if (audio.isEmpty()) {
            return ListenOutcome.Failed(FailReason.FileEmpty, null)
        }
        MicrophoneSession.yieldToManual()
        return MicrophoneSession.manual {
            recognizeFileWhileHolding(audio, data, device, cacheDir, onProgress)
        }
    }

    suspend fun recognize(
        data: LibrezamData,
        device: ShazamLocale,
        cacheDir: File,
        onProgress: (ListenProgress) -> Unit,
    ): ListenOutcome {
        // Manual recognition owns the microphone. An automatic capture aborts and waits.
        MicrophoneSession.yieldToManual()
        return MicrophoneSession.manual {
            recognizeWhileHolding(data, device, cacheDir, onProgress)
        }
    }

    /**
     * Records one clip. [RecordedClip.Yielded] means a manual recognition asked for the mic
     * and this clip should be discarded.
     */
    suspend fun recordClip(durationMs: Long): RecordedClip = withContext(Dispatchers.IO) {
        MicrophoneSession.shared {
            if (MicrophoneSession.yielded) return@shared RecordedClip.Yielded
            val capture = PcmCapture()
            if (!capture.start()) return@shared RecordedClip.Unavailable
            val started = SystemClock.elapsedRealtime()
            try {
                while (SystemClock.elapsedRealtime() - started < durationMs) {
                    if (!coroutineContext.isActive) throw CancellationException()
                    if (MicrophoneSession.yielded) return@shared RecordedClip.Yielded
                    delay(50)
                }
                val wav = capture.snapshotWav(durationMs.toInt())
                if (wav.size <= 44 + 1000) RecordedClip.Unavailable else RecordedClip.Audio(wav)
            } finally {
                capture.stop()
            }
        }
    }

    suspend fun recognizeBackend(
        wav: ByteArray,
        backend: String,
        data: LibrezamData,
        device: ShazamLocale,
        cacheDir: File,
        clipMs: Int,
    ): ListenOutcome = withContext(Dispatchers.IO) {
        val options = recognitionOptions(data, device)
        val tmpDir = File(cacheDir, "librezam-tmp").apply { mkdirs() }.absolutePath
        try {
            if (!coroutineContext.isActive) throw CancellationException()
            val json = NativeLibrezam.recognize(wav, backend, options, tmpDir)
            ListenOutcome.Match(parseRecognitionJson(json, clipMs))
        } catch (error: CancellationException) {
            throw error
        } catch (error: UnsatisfiedLinkError) {
            ListenOutcome.Failed(FailReason.Native, error.message)
        } catch (error: NativeException) {
            ListenOutcome.Failed(FailReason.NotRecognized, error.message)
        } catch (error: IllegalArgumentException) {
            ListenOutcome.Failed(FailReason.NotRecognized, error.message)
        }
    }

    private suspend fun recognizeFileWhileHolding(
        audio: ByteArray,
        data: LibrezamData,
        device: ShazamLocale,
        cacheDir: File,
        onProgress: (ListenProgress) -> Unit,
    ): ListenOutcome = withContext(Dispatchers.IO) {
        val rules = data.fallbackRules.sortedBy { it.durationMs }.ifEmpty { FallbackRules.default }
        val options = recognitionOptions(data, device)
        val tmpDir = File(cacheDir, "librezam-tmp").apply { mkdirs() }.absolutePath
        var lastError: String? = null
        for ((index, rule) in rules.withIndex()) {
            for (backend in rule.backends) {
                if (!coroutineContext.isActive) throw CancellationException()
                onProgress(ListenProgress.Querying(0, rules, index, backend))
                try {
                    val json = NativeLibrezam.recognize(audio, backend, options, tmpDir)
                    val track = parseRecognitionJson(json, rule.durationMs)
                    return@withContext ListenOutcome.Match(track)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: UnsatisfiedLinkError) {
                    return@withContext ListenOutcome.Failed(FailReason.Native, error.message)
                } catch (error: NativeException) {
                    lastError = error.message
                } catch (error: IllegalArgumentException) {
                    lastError = error.message
                }
            }
        }
        ListenOutcome.Failed(FailReason.NotRecognized, lastError)
    }

    private suspend fun recognizeWhileHolding(
        data: LibrezamData,
        device: ShazamLocale,
        cacheDir: File,
        onProgress: (ListenProgress) -> Unit,
    ): ListenOutcome = withContext(Dispatchers.IO) {
        val rules = data.fallbackRules.sortedBy { it.durationMs }.ifEmpty { FallbackRules.default }
        val capture = PcmCapture()
        if (!capture.start()) {
            return@withContext ListenOutcome.Failed(FailReason.Microphone, null)
        }
        val started = SystemClock.elapsedRealtime()
        var lastError: String? = null
        var sawAudio = false
        try {
            val options = recognitionOptions(data, device)
            val tmpDir = File(cacheDir, "librezam-tmp").apply { mkdirs() }.absolutePath
            for ((index, rule) in rules.withIndex()) {
                while (SystemClock.elapsedRealtime() - started < rule.durationMs) {
                    if (!coroutineContext.isActive) throw CancellationException()
                    onProgress(ListenProgress.Listening(SystemClock.elapsedRealtime() - started, rules, index))
                    delay(80)
                }
                val wav = capture.snapshotWav()
                if (wav.size > 44 + 1000) sawAudio = true
                for (backend in rule.backends) {
                    val elapsed = SystemClock.elapsedRealtime() - started
                    onProgress(ListenProgress.Querying(elapsed, rules, index, backend))
                    try {
                        val json = NativeLibrezam.recognize(wav, backend, options, tmpDir)
                        val track = parseRecognitionJson(json, rule.durationMs)
                        return@withContext ListenOutcome.Match(track)
                    } catch (error: UnsatisfiedLinkError) {
                        return@withContext ListenOutcome.Failed(FailReason.Native, error.message)
                    } catch (error: NativeException) {
                        lastError = error.message
                    } catch (error: IllegalArgumentException) {
                        lastError = error.message
                    }
                }
            }
            val reason = if (sawAudio) FailReason.NotRecognized else FailReason.Empty
            ListenOutcome.Failed(reason, lastError)
        } finally {
            capture.stop()
        }
    }
}

private class PcmCapture {
    private val pcm = ByteArrayOutputStream()
    private val lock = Any()
    private var sampleRate = 44100

    @Volatile
    private var running = false
    private var thread: Thread? = null
    private var record: AudioRecord? = null

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        val rates = intArrayOf(44100, 48000, 16000)
        for (rate in rates) {
            val min = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (min <= 0) continue
            val audio = try {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    min * 2,
                )
            } catch (_: SecurityException) {
                return false
            } catch (_: IllegalArgumentException) {
                continue
            }
            if (audio.state != AudioRecord.STATE_INITIALIZED) {
                audio.release()
                continue
            }
            try {
                audio.startRecording()
            } catch (_: IllegalStateException) {
                audio.release()
                continue
            }
            if (audio.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                audio.release()
                continue
            }
            sampleRate = rate
            record = audio
            running = true
            thread = Thread({
                val buffer = ByteArray(min)
                while (running) {
                    val read = audio.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        synchronized(lock) { pcm.write(buffer, 0, read) }
                    }
                }
            }, "librezam-mic")
            thread?.start()
            return true
        }
        return false
    }

    fun snapshotWav(maxMs: Int = 0): ByteArray {
        var bytes = synchronized(lock) { pcm.toByteArray() }
        if (maxMs > 0) {
            var maxBytes = (sampleRate.toLong() * maxMs / 1000L * 2).toInt()
            if (maxBytes % 2 != 0) maxBytes -= 1
            if (maxBytes > 0 && bytes.size > maxBytes) {
                bytes = bytes.copyOfRange(bytes.size - maxBytes, bytes.size)
            }
        }
        return pcm16LeToWav(bytes, sampleRate)
    }

    fun stop() {
        running = false
        try {
            thread?.join(500)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        try {
            record?.stop()
        } catch (_: IllegalStateException) {
            // Already stopped.
        }
        record?.release()
        record = null
    }
}

/**
 * One microphone owner at a time. Automatic capture uses [shared] and steps aside when
 * [yieldToManual] is set, so a tap can record without waiting out the rest of the clip.
 */
internal object MicrophoneSession {
    private val mutex = Mutex()

    @Volatile
    var yielded = false
        private set

    fun yieldToManual() {
        yielded = true
    }

    suspend fun <T> manual(block: suspend () -> T): T {
        yielded = true
        try {
            mutex.lock()
        } catch (error: CancellationException) {
            yielded = false
            throw error
        }
        try {
            yielded = false
            return block()
        } finally {
            mutex.unlock()
        }
    }

    suspend fun <T> shared(block: suspend () -> T): T {
        mutex.lock()
        try {
            return block()
        } finally {
            mutex.unlock()
        }
    }
}
