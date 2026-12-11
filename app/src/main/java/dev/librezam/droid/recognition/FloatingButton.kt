package dev.librezam.droid.recognition

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import dev.librezam.droid.R

object FloatingButton {
    fun isOn(context: Context): Boolean =
        prefs(context).getBoolean(ENABLED, false) && Settings.canDrawOverlays(context)

    fun enableOrAsk(context: Context): Boolean {
        if (!Settings.canDrawOverlays(context)) {
            prefs(context).edit().putBoolean(PENDING, true).apply()
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(context, R.string.floating_button_permission_failed, Toast.LENGTH_LONG).show()
            }
            return false
        }
        enable(context)
        return true
    }

    fun enable(context: Context) {
        prefs(context).edit().putBoolean(ENABLED, true).putBoolean(PENDING, false).apply()
        FloatingButtonService.start(context)
    }

    fun disable(context: Context) {
        remember(context, enabled = false)
        context.stopService(Intent(context, FloatingButtonService::class.java))
    }

    internal fun remember(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(ENABLED, enabled).putBoolean(PENDING, false).apply()
    }

    fun sync(context: Context) {
        val granted = Settings.canDrawOverlays(context)
        val stored = prefs(context)
        if (stored.getBoolean(PENDING, false) && granted) {
            stored.edit().putBoolean(PENDING, false).putBoolean(ENABLED, true).apply()
        }
        val enabled = stored.getBoolean(ENABLED, false)
        if (enabled && granted) {
            FloatingButtonService.start(context)
        } else if (enabled && !granted) {
            stored.edit().putBoolean(ENABLED, false).apply()
            context.stopService(Intent(context, FloatingButtonService::class.java))
        }
    }

    internal fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(ENABLED, false)

    internal fun position(context: Context): Pair<Float, Float>? {
        val stored = prefs(context)
        if (!stored.contains(X)) return null
        return stored.getFloat(X, 0f) to stored.getFloat(Y, 0.45f)
    }

    internal fun savePosition(context: Context, xFraction: Float, yFraction: Float) {
        prefs(context).edit().putFloat(X, xFraction).putFloat(Y, yFraction).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private const val PREFS = "librezam_ui"
    private const val ENABLED = "floating_button"
    private const val PENDING = "floating_button_pending"
    private const val X = "floating_button_x"
    private const val Y = "floating_button_y"
}
