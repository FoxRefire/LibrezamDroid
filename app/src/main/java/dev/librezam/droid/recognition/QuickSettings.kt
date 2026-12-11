package dev.librezam.droid.recognition

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.widget.Toast
import androidx.core.content.ContextCompat
import dev.librezam.droid.R

fun requestRecognizeTile(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, R.string.qs_tile_add_manual, Toast.LENGTH_LONG).show()
        return
    }
    val manager = context.getSystemService(StatusBarManager::class.java)
    if (manager == null) {
        Toast.makeText(context, R.string.qs_tile_add_manual, Toast.LENGTH_LONG).show()
        return
    }
    try {
        manager.requestAddTileService(
            ComponentName(context, RecognizeTileService::class.java),
            context.getString(R.string.qs_tile_label),
            Icon.createWithResource(context, R.drawable.ic_qs_recognize),
            ContextCompat.getMainExecutor(context),
        ) { result ->
            val message = when (result) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> R.string.qs_tile_added
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> R.string.qs_tile_already_added
                else -> R.string.qs_tile_not_added
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    } catch (_: Exception) {
        Toast.makeText(context, R.string.qs_tile_add_manual, Toast.LENGTH_LONG).show()
    }
}
