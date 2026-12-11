package dev.librezam.droid

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dev.librezam.droid.recognition.AutoRecognition
import dev.librezam.droid.recognition.FloatingButton
import dev.librezam.droid.ui.AppNav
import dev.librezam.droid.ui.LibrezamTheme
import dev.librezam.droid.ui.applyAppLanguage

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        val store = (application as LibrezamApp).store
        setContent {
            val data by store.data.collectAsState()
            LaunchedEffect(data.language) {
                applyAppLanguage(data.language)
            }
            LibrezamTheme {
                AppNav(store)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        FloatingButton.sync(this)
        AutoRecognition.sync(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val recognition = (application as LibrezamApp).recognition
        when {
            intent.getBooleanExtra(EXTRA_LISTEN, false) -> recognition.armUiStart()
            intent.getBooleanExtra(EXTRA_SHOW, false) -> {
                recognition.requestNavigateHome()
                recognition.showFromHistory(intent.getLongExtra(EXTRA_TIMESTAMP, 0L))
            }
        }
        intent.removeExtra(EXTRA_LISTEN)
        intent.removeExtra(EXTRA_SHOW)
        intent.removeExtra(EXTRA_TIMESTAMP)
    }

    companion object {
        private const val EXTRA_LISTEN = "dev.librezam.droid.extra.LISTEN"
        private const val EXTRA_SHOW = "dev.librezam.droid.extra.SHOW"
        private const val EXTRA_TIMESTAMP = "dev.librezam.droid.extra.TIMESTAMP"

        fun intent(context: Context, listen: Boolean, historyTimestamp: Long = 0L): Intent =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                if (listen) {
                    putExtra(EXTRA_LISTEN, true)
                } else {
                    putExtra(EXTRA_SHOW, true)
                    if (historyTimestamp > 0L) putExtra(EXTRA_TIMESTAMP, historyTimestamp)
                }
            }
    }
}
