package dev.librezam.droid.recognition

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.librezam.core.Backends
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
import kotlinx.coroutines.launch

/**
 * Keeps microphone capture legal while the activity is in the background.
 * A quick settings tile is a user action, so Android allows this process to enter
 * the foreground from that tap and record until recognition finishes.
 */
class RecognitionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val controller by lazy { (application as LibrezamApp).recognition }

    private var watchGeneration = 0
    private var observeJob: Job? = null
    private var commandStartId = 0
    private var postedKey: String? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        commandStartId = startId
        when (intent?.action) {
            ACTION_CANCEL -> cancelRecognition()
            else -> startRecognition()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        detachWatch()
        scope.cancel()
        if (controller.phase.value is Phase.Listening) controller.cancel()
        super.onDestroy()
    }

    private fun startRecognition() {
        detachWatch()
        NotificationManagerCompat.from(this).cancel(RecognitionNotifications.RESULT_ID)
        val result = controller.arm()
        if (!enterForeground()) {
            controller.disarm()
            return
        }
        if (result == StartResult.Started) controller.launch()
        watch()
    }

    private fun cancelRecognition() {
        if (!enterForeground()) return
        val watching = observeJob?.isActive == true
        controller.cancel()
        if (!watching) finish(watchGeneration, Phase.Idle)
    }

    private fun watch() {
        val generation = ++watchGeneration
        observeJob?.cancel()
        observeJob = scope.launch {
            try {
                controller.phase.collect { phase ->
                    if (generation != watchGeneration) return@collect
                    if (phase is Phase.Listening) {
                        updateOngoing(phase)
                    } else {
                        finish(generation, phase)
                        throw CancellationException()
                    }
                }
            } catch (_: CancellationException) {
                // Replaced by a newer watch, or the service is stopping.
            }
        }
    }

    private fun detachWatch() {
        watchGeneration++
        observeJob?.cancel()
        observeJob = null
    }

    private fun finish(generation: Int, phase: Phase) {
        if (generation != watchGeneration) return
        watchGeneration++
        val context = withAppLanguage()
        val manager = NotificationManagerCompat.from(this)
        when (phase) {
            is Phase.Match, is Phase.Failed -> {
                if (isAppVisible()) {
                    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                } else {
                    postResult(context, manager, phase)
                }
            }
            else -> {
                manager.cancel(RecognitionNotifications.RESULT_ID)
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            }
        }
        stopSelf(commandStartId)
    }

    private fun enterForeground(): Boolean {
        val context = withAppLanguage()
        RecognitionNotifications.ensureChannels(context)
        val phase = controller.phase.value as? Phase.Listening
        val text = phase?.let(context::listeningStatus) ?: context.getString(R.string.listening)
        return try {
            ServiceCompat.startForeground(
                this,
                RecognitionNotifications.ONGOING_ID,
                ongoingNotification(context, text),
                microphoneType(),
            )
            postedKey = phase?.backend ?: "listen"
            true
        } catch (error: Exception) {
            if (!isStartBlocked(error)) throw error
            tryOpenApp()
            stopSelf()
            false
        }
    }

    private fun updateOngoing(phase: Phase.Listening) {
        val key = phase.backend ?: "listen"
        if (key == postedKey) return
        postedKey = key
        val context = withAppLanguage()
        NotificationManagerCompat.from(this).notify(
            RecognitionNotifications.ONGOING_ID,
            ongoingNotification(context, context.listeningStatus(phase)),
        )
    }

    private fun ongoingNotification(context: Context, text: String): Notification {
        val whenMs = controller.startedAtWall.takeIf { it > 0L } ?: System.currentTimeMillis()
        return NotificationCompat.Builder(context, RecognitionNotifications.LISTEN_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_recognize)
            .setColor(BRAND)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setWhen(whenMs)
            .setUsesChronometer(true)
            .setContentIntent(openAppPending(listen = false))
            .addAction(
                NotificationCompat.Action(
                    0,
                    context.getString(R.string.notification_stop),
                    cancelPending(),
                ),
            )
            .build()
    }

    private fun postResult(context: Context, manager: NotificationManagerCompat, phase: Phase) {
        val notification = resultNotification(context, phase)
        val canPost = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (canPost) {
            manager.notify(RecognitionNotifications.RESULT_ID, notification)
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } else {
            manager.notify(RecognitionNotifications.ONGOING_ID, notification)
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        }
    }

    private fun resultNotification(context: Context, phase: Phase): Notification {
        val builder = NotificationCompat.Builder(context, RecognitionNotifications.RESULT_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_recognize)
            .setColor(BRAND)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        val timestamp = (phase as? Phase.Match)?.track?.timestamp ?: 0L
        builder.setContentIntent(openAppPending(listen = false, historyTimestamp = timestamp))
        when (phase) {
            is Phase.Match -> {
                val track = phase.track
                builder.setContentTitle(track.title.ifBlank { context.getString(R.string.app_name) })
                builder.setContentText(track.artist)
                if (track.backend.isNotBlank()) builder.setSubText(Backends.label(track.backend))
                val lines = listOf(track.artist, track.album).filter { it.isNotBlank() }
                if (lines.isNotEmpty()) {
                    builder.setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
                }
                val store = (application as LibrezamApp).store
                val link = visibleLinks(track, store.data.value.selectedProviders).firstOrNull()
                if (link != null) {
                    val (provider, url) = link
                    viewPending(url)?.let { pending ->
                        builder.addAction(NotificationCompat.Action(0, provider.name, pending))
                    }
                }
            }
            is Phase.Failed -> {
                builder.setContentTitle(context.getString(R.string.app_name))
                builder.setContentText(context.recognitionFailure(phase.reason, phase.source))
                phase.detail?.takeIf { it.isNotBlank() }?.let { detail ->
                    builder.setStyle(NotificationCompat.BigTextStyle().bigText(detail))
                }
            }
            else -> builder.setContentTitle(context.getString(R.string.app_name))
        }
        return builder.build()
    }

    private fun openAppPending(listen: Boolean, historyTimestamp: Long = 0L): PendingIntent {
        val requestCode = when {
            listen -> 11
            historyTimestamp > 0L -> historyTimestamp.hashCode()
            else -> 10
        }
        return PendingIntent.getActivity(
            this,
            requestCode,
            MainActivity.intent(this, listen, historyTimestamp),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun cancelPending(): PendingIntent {
        val intent = Intent(this, RecognitionService::class.java).setAction(ACTION_CANCEL)
        return PendingIntent.getService(
            this,
            12,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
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

    private fun tryOpenApp() {
        try {
            startActivity(MainActivity.intent(this, listen = true))
        } catch (_: Exception) {
            // Starting an activity from the background can be refused.
        }
    }

    private fun microphoneType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }

    private fun isAppVisible(): Boolean {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    companion object {
        private const val ACTION_START = "dev.librezam.droid.action.START_RECOGNITION"
        private const val ACTION_CANCEL = "dev.librezam.droid.action.CANCEL_RECOGNITION"
        private const val BRAND = 0xFF1A70D8.toInt()

        fun start(context: Context) {
            val intent = Intent(context, RecognitionService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun cancel(context: Context) {
            val intent = Intent(context, RecognitionService::class.java).setAction(ACTION_CANCEL)
            ContextCompat.startForegroundService(context, intent)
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

internal object RecognitionNotifications {
        const val LISTEN_CHANNEL = "librezam_listen"
        const val RESULT_CHANNEL = "librezam_result"
        const val OVERLAY_CHANNEL = "librezam_overlay"
        const val AUTO_CHANNEL = "librezam_auto"
    const val ONGOING_ID = 1001
    const val RESULT_ID = 1002
    const val AUTO_ID = 1004

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val listen = NotificationChannel(
            LISTEN_CHANNEL,
            context.getString(R.string.notification_channel_listen),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.notification_channel_listen_description)
            setSound(null, null)
            enableVibration(false)
        }
        val result = NotificationChannel(
            RESULT_CHANNEL,
            context.getString(R.string.notification_channel_result),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_result_description)
            setSound(null, null)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 30, 60, 30)
        }
        val overlay = NotificationChannel(
            OVERLAY_CHANNEL,
            context.getString(R.string.floating_button_channel),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.floating_button_channel_description)
            setSound(null, null)
            enableVibration(false)
        }
        val auto = NotificationChannel(
            AUTO_CHANNEL,
            context.getString(R.string.auto_recognition_channel),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.auto_recognition_channel_description)
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(listen)
        manager.createNotificationChannel(result)
        manager.createNotificationChannel(overlay)
        manager.createNotificationChannel(auto)
    }
}
