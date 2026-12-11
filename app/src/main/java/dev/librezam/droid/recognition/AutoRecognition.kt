package dev.librezam.droid.recognition

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

/**
 * Background listening, matching the Librezam extension: every [INTERVAL_MS], record
 * [RECORD_MS] of audio and recognize it with Shazam only.
 */
object AutoRecognition {
    const val INTERVAL_MS = 9_000L
    const val RECORD_MS = 7_200
    const val BACKEND = "shazam"

    fun isOn(context: Context): Boolean = isEnabled(context) && microphoneGranted(context)

    fun enable(context: Context) {
        prefs(context).edit().putBoolean(ENABLED, true).apply()
        AutoRecognitionService.start(context)
    }

    fun disable(context: Context) {
        remember(context, enabled = false)
        context.stopService(Intent(context, AutoRecognitionService::class.java))
    }

    fun sync(context: Context) {
        if (!isEnabled(context)) {
            context.stopService(Intent(context, AutoRecognitionService::class.java))
            return
        }
        if (!microphoneGranted(context)) {
            remember(context, enabled = false)
            context.stopService(Intent(context, AutoRecognitionService::class.java))
            return
        }
        AutoRecognitionService.start(context)
    }

    internal fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(ENABLED, false)

    internal fun remember(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(ENABLED, enabled).apply()
    }

    private fun microphoneGranted(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private const val PREFS = "librezam_ui"
    private const val ENABLED = "auto_recognition"
}
