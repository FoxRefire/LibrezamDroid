package dev.librezam.droid

import android.app.Application
import android.content.Context
import dev.librezam.core.LibrezamData
import dev.librezam.core.LibrezamStore
import dev.librezam.droid.recognition.AutoRecognition
import dev.librezam.droid.recognition.FloatingButton
import dev.librezam.droid.recognition.RecognitionController
import dev.librezam.droid.recognition.RecognitionNotifications
import dev.librezam.droid.ui.applyAppLanguage
import dev.librezam.droid.ui.withAppLanguage
import java.io.File

class LibrezamApp : Application() {
    lateinit var store: LibrezamStore
        private set

    lateinit var recognition: RecognitionController
        private set

    override fun onCreate() {
        super.onCreate()
        store = LibrezamStore(File(filesDir, "librezam.json"))
        applyCredentialDefaults(store)
        recognition = RecognitionController(this, store)
        applyAppLanguage(store.data.value.language)
        RecognitionNotifications.ensureChannels(withAppLanguage())
        FloatingButton.sync(this)
        AutoRecognition.sync(this)
    }

    private fun applyCredentialDefaults(store: LibrezamStore) {
        val prefs = getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(CREDENTIAL_DEFAULTS_APPLIED, false)) return
        store.update { data ->
            data.copy(
                auddToken = data.auddToken.ifBlank { LibrezamData.DEFAULT_AUDD_TOKEN },
                neteaseProxyUrl = data.neteaseProxyUrl.ifBlank { LibrezamData.DEFAULT_NETEASE_PROXY },
            )
        }
        prefs.edit().putBoolean(CREDENTIAL_DEFAULTS_APPLIED, true).apply()
    }

    private companion object {
        const val UI_PREFS = "librezam_ui"
        const val CREDENTIAL_DEFAULTS_APPLIED = "credential_defaults_applied"
    }
}
