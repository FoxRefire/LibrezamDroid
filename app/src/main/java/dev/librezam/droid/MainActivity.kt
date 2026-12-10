package dev.librezam.droid

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dev.librezam.droid.ui.AppNav
import dev.librezam.droid.ui.LibrezamTheme
import dev.librezam.droid.ui.applyAppLanguage

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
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
}
