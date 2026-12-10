package dev.librezam.droid.ui

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dev.librezam.core.LibrezamStore

private object Routes {
    const val Home = "home"
    const val Settings = "settings"
    const val Backends = "settings/backends"
    const val Api = "settings/api"
    const val Streaming = "settings/streaming"
    const val History = "settings/history"
    const val Misc = "settings/misc"
}

@Composable
fun AppNav(store: LibrezamStore) {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = Routes.Home) {
        composable(Routes.Home) {
            RecognizeScreen(onOpenSettings = { nav.navigate(Routes.Settings) })
        }
        composable(Routes.Settings) {
            SettingsMenuScreen(
                onBack = { nav.popBackStack() },
                onBackends = { nav.navigate(Routes.Backends) },
                onApi = { nav.navigate(Routes.Api) },
                onStreaming = { nav.navigate(Routes.Streaming) },
                onHistory = { nav.navigate(Routes.History) },
                onMisc = { nav.navigate(Routes.Misc) },
            )
        }
        composable(Routes.Backends) { BackendSettingsScreen(store, onBack = { nav.popBackStack() }) }
        composable(Routes.Api) { ApiSettingsScreen(store, onBack = { nav.popBackStack() }) }
        composable(Routes.Streaming) { StreamingSettingsScreen(store, onBack = { nav.popBackStack() }) }
        composable(Routes.History) { HistorySettingsScreen(store, onBack = { nav.popBackStack() }) }
        composable(Routes.Misc) { MiscSettingsScreen(store, onBack = { nav.popBackStack() }) }
    }
}
