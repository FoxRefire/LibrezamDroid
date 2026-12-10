package dev.librezam.droid

import android.app.Application
import dev.librezam.core.LibrezamStore
import dev.librezam.droid.ui.applyAppLanguage
import java.io.File

class LibrezamApp : Application() {
    lateinit var store: LibrezamStore
        private set

    override fun onCreate() {
        super.onCreate()
        store = LibrezamStore(File(filesDir, "librezam.json"))
        applyAppLanguage(store.data.value.language)
    }
}
