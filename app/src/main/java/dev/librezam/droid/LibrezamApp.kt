package dev.librezam.droid

import android.app.Application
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
        recognition = RecognitionController(this, store)
        applyAppLanguage(store.data.value.language)
        RecognitionNotifications.ensureChannels(withAppLanguage())
        FloatingButton.sync(this)
        AutoRecognition.sync(this)
    }
}
