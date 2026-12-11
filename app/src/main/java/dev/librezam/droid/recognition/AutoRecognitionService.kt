package dev.librezam.droid.recognition

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.librezam.core.Backends
import dev.librezam.core.Track
import dev.librezam.core.visibleLinks
import dev.librezam.droid.LibrezamApp
import dev.librezam.droid.MainActivity
import dev.librezam.droid.R
import dev.librezam.droid.ui.withAppLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.coroutineContext

/**
 * Keeps recording while the app is in the background. Each cycle records 7200 ms,
 * recognizes that clip with Shazam, then waits until 9000 ms have passed since the
 * cycle started. A manual recognition takes the microphone immediately.
 */
class AutoRecognitionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val recognizer = MicrophoneRecognizer()
    private val controller by lazy { (application as LibrezamApp).recognition }

    private var loop: Job? = null
    private var wake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            AutoRecognition.remember(this, enabled = false)
            shutdown()
            return START_NOT_STICKY
        }
        if (!AutoRecognition.isEnabled(this)) {
            shutdown()
            return START_NOT_STICKY
        }
        if (!enterForeground()) return START_NOT_STICKY
        ensureLoop()
        return START_STICKY
    }

    override fun onDestroy() {
        loop?.cancel()
        scope.cancel()
        releaseWake()
        super.onDestroy()
    }

    private fun ensureLoop() {
        if (loop?.isActive == true) return
        loop = scope.launch { runLoop() }
    }

    private suspend fun runLoop() {
        val app = application as LibrezamApp
        coroutineScope {
            val inFlight = AtomicInteger()
            while (coroutineContext.isActive) {
                if (!microphoneGranted()) {
                    AutoRecognition.remember(this@AutoRecognitionService, enabled = false)
                    shutdown()
                    return@coroutineScope
                }
                val started = SystemClock.elapsedRealtime()
                when (val clip = recognizer.recordClip(AutoRecognition.RECORD_MS.toLong())) {
                    RecordedClip.Yielded -> delay(YIELD_BACKOFF_MS)
                    RecordedClip.Unavailable -> delay(AutoRecognition.INTERVAL_MS)
                    is RecordedClip.Audio -> {
                        // Recognition does not need the microphone, so the next clip can start
                        // on the 9000 ms mark while Shazam is still answering.
                        if (inFlight.get() < 2) {
                            inFlight.incrementAndGet()
                            val wav = clip.wav
                            val data = app.store.data.value
                            launch {
                                try {
                                    val outcome = try {
                                        recognizer.recognizeBackend(
                                            wav = wav,
                                            backend = AutoRecognition.BACKEND,
                                            data = data,
                                            device = controller.deviceLocale(),
                                            cacheDir = app.cacheDir,
                                            clipMs = AutoRecognition.RECORD_MS,
                                        )
                                    } catch (error: CancellationException) {
                                        throw error
                                    } catch (_: Exception) {
                                        null
                                    }
                                    if (coroutineContext.isActive && outcome is ListenOutcome.Match) {
                                        controller.saveAutomaticMatch(outcome.track)?.let(::announce)
                                    }
                                } finally {
                                    inFlight.decrementAndGet()
                                }
                            }
                        }
                        val remain = AutoRecognition.INTERVAL_MS - (SystemClock.elapsedRealtime() - started)
                        if (remain > 0) delay(remain)
                    }
                }
            }
        }
    }

    private fun announce(track: Track) {
        val context = withAppLanguage()
        val status = listOf(track.artist, track.title).filter { it.isNotBlank() }.joinToString(" — ")
        if (status.isNotBlank()) {
            NotificationManagerCompat.from(this).notify(
                RecognitionNotifications.AUTO_ID,
                ongoing(context, status),
            )
        }
        val store = (application as LibrezamApp).store
        if (!store.data.value.showAutomaticRecognitionNotifications) return
        if (!notificationsAllowed()) return
        NotificationManagerCompat.from(this).notify(
            RecognitionNotifications.RESULT_ID,
            resultNotification(context, track),
        )
    }

    private fun enterForeground(): Boolean {
        val context = withAppLanguage()
        RecognitionNotifications.ensureChannels(context)
        return try {
            ServiceCompat.startForeground(
                this,
                RecognitionNotifications.AUTO_ID,
                ongoing(context, context.getString(R.string.auto_recognition_notification)),
                microphoneType(),
            )
            acquireWake()
            true
        } catch (error: Exception) {
            if (!isStartBlocked(error)) throw error
            stopSelf()
            false
        }
    }

    private fun ongoing(context: Context, text: String): Notification {
        val open = PendingIntent.getActivity(
            this,
            14,
            Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP,
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this,
            15,
            Intent(this, AutoRecognitionService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, RecognitionNotifications.AUTO_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_recognize)
            .setColor(BRAND)
            .setContentTitle(context.getString(R.string.auto_recognition))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(open)
            .addAction(NotificationCompat.Action(0, context.getString(R.string.notification_stop), stop))
            .build()
    }

    private fun resultNotification(context: Context, track: Track): Notification {
        val open = PendingIntent.getActivity(
            this,
            track.timestamp.hashCode(),
            MainActivity.intent(this, listen = false, track.timestamp),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, RecognitionNotifications.RESULT_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_recognize)
            .setColor(BRAND)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentTitle(track.title.ifBlank { context.getString(R.string.app_name) })
            .setContentText(track.artist)
            .setContentIntent(open)
        if (track.backend.isNotBlank()) {
            builder.setSubText(Backends.label(track.backend))
        }
        val lines = listOf(track.artist, track.album).filter { it.isNotBlank() }
        if (lines.isNotEmpty()) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
        }
        val store = (application as LibrezamApp).store
        val link = visibleLinks(track, store.data.value.selectedProviders).firstOrNull()
        if (link != null) {
            viewPending(link.second)?.let { pending ->
                builder.addAction(NotificationCompat.Action(0, link.first.name, pending))
            }
        }
        return builder.build()
    }

    private fun viewPending(url: String): PendingIntent? {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "https" && scheme != "http" && scheme != "spotify") return null
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(
            this,
            url.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun shutdown() {
        loop?.cancel()
        loop = null
        releaseWake()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun acquireWake() {
        if (wake?.isHeld == true) return
        val power = getSystemService(PowerManager::class.java) ?: return
        wake = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "librezam:auto").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun releaseWake() {
        try {
            if (wake?.isHeld == true) wake?.release()
        } catch (_: RuntimeException) {
            // Already released.
        }
        wake = null
    }

    private fun microphoneGranted(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun notificationsAllowed(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private fun microphoneType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }

    companion object {
        private const val ACTION_STOP = "dev.librezam.droid.action.STOP_AUTO_RECOGNITION"
        private const val BRAND = 0xFF1A70D8.toInt()
        private const val YIELD_BACKOFF_MS = 30L

        fun start(context: Context) {
            val intent = Intent(context, AutoRecognitionService::class.java)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
                // A background start can be refused. The next time the app is open, sync retries.
            }
        }

        private fun isStartBlocked(error: Exception): Boolean {
            val name = error.javaClass.name
            return error is SecurityException ||
                name == "android.app.ForegroundServiceStartNotAllowedException" ||
                name == "android.app.InvalidForegroundServiceTypeException" ||
                name == "android.app.MissingForegroundServiceTypeException" ||
                name == "android.app.ForegroundServiceTypeException"
        }
    }
}
