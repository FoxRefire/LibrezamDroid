package dev.librezam.droid.recognition

import android.Manifest
import android.app.PendingIntent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import dev.librezam.droid.LibrezamApp
import dev.librezam.droid.MainActivity
import dev.librezam.droid.R
import dev.librezam.droid.ui.withAppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class RecognizeTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watchJob: Job? = null
    private var listening = false
    private var rendered: String? = null

    override fun onStartListening() {
        listening = true
        rendered = null
        watchJob?.cancel()
        watchJob = scope.launch {
            controller().phase.collect { phase ->
                if (listening) render(phase)
            }
        }
    }

    override fun onStopListening() {
        listening = false
        watchJob?.cancel()
        watchJob = null
    }

    override fun onClick() {
        val controller = controller()
        if (controller.isRunning) {
            RecognitionService.cancel(this)
            return
        }
        if (!microphoneGranted()) {
            openApp(listen = true)
            return
        }
        try {
            RecognitionService.start(this)
        } catch (_: IllegalStateException) {
            openApp(listen = true)
        } catch (_: SecurityException) {
            openApp(listen = true)
        }
    }

    override fun onDestroy() {
        listening = false
        watchJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun render(phase: Phase) {
        if (!listening) return
        val tile = qsTile ?: return
        val context = withAppLanguage()
        val subtitle = subtitle(context, phase)
        val state = if (phase is Phase.Listening) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        val key = "$state|$subtitle"
        if (key == rendered) return
        rendered = key
        tile.label = context.getString(R.string.qs_tile_label)
        tile.state = state
        tile.icon = Icon.createWithResource(this, R.drawable.ic_qs_recognize)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = subtitle
        }
        try {
            tile.updateTile()
        } catch (_: IllegalStateException) {
            // The panel closed between the listening check and this update.
        }
    }

    private fun subtitle(context: android.content.Context, phase: Phase): String = when (phase) {
        Phase.Idle -> context.getString(R.string.qs_tile_idle)
        is Phase.Listening -> context.listeningStatus(phase)
        is Phase.Match -> listOf(phase.track.title, phase.track.artist)
            .filter { it.isNotBlank() }
            .joinToString(" — ")
            .ifBlank { context.getString(R.string.qs_tile_label) }
        is Phase.Failed -> context.recognitionFailure(phase.reason, phase.source)
    }

    private fun openApp(listen: Boolean) {
        val intent = MainActivity.intent(this, listen)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pending = PendingIntent.getActivity(
                    this,
                    if (listen) 11 else 10,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                startActivityAndCollapse(pending)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        } catch (_: Exception) {
            // The panel could not hand off to the activity.
        }
    }

    private fun microphoneGranted(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun controller(): RecognitionController = (application as LibrezamApp).recognition
}
