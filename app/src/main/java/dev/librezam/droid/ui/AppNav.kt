package dev.librezam.droid.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dev.librezam.core.LibrezamStore
import dev.librezam.droid.LibrezamApp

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
    val context = LocalContext.current
    val nav = rememberNavController()
    val recognition = (context.applicationContext as LibrezamApp).recognition
    val navigateHome by recognition.navigateHome.collectAsState()
    val uiStart by recognition.uiStart.collectAsState()
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }
    LaunchedEffect(Unit) {
        if (uiStart) return@LaunchedEffect
        requestNotificationPermission(context) { notificationPermission.launch(it) }
    }
    LaunchedEffect(navigateHome) {
        if (navigateHome > 0) nav.popBackStack(Routes.Home, inclusive = false)
    }
    NavHost(navController = nav, startDestination = Routes.Home) {
        composable(Routes.Home) {
            RecognizeScreen(onOpenSettings = { nav.navigate(Routes.Settings) })
        }
        composable(Routes.Settings) { entry ->
            SettingsMenuScreen(
                onBack = { entry.goBack(nav) },
                onBackends = { nav.navigate(Routes.Backends) },
                onApi = { nav.navigate(Routes.Api) },
                onStreaming = { nav.navigate(Routes.Streaming) },
                onHistory = { nav.navigate(Routes.History) },
                onMisc = { nav.navigate(Routes.Misc) },
            )
        }
        composable(Routes.Backends) { entry -> BackendSettingsScreen(store, onBack = { entry.goBack(nav) }) }
        composable(Routes.Api) { entry -> ApiSettingsScreen(store, onBack = { entry.goBack(nav) }) }
        composable(Routes.Streaming) { entry -> StreamingSettingsScreen(store, onBack = { entry.goBack(nav) }) }
        composable(Routes.History) { entry -> HistorySettingsScreen(store, onBack = { entry.goBack(nav) }) }
        composable(Routes.Misc) { entry -> MiscSettingsScreen(store, onBack = { entry.goBack(nav) }) }
    }
}

// The leaving screen stays composed through its exit fade. Popping drops that
// entry below STARTED immediately, so a second tap cannot remove the screen under it.
private fun NavBackStackEntry.goBack(nav: NavHostController) {
    if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
    if (nav.previousBackStackEntry == null) return
    nav.popBackStack()
}

private fun requestNotificationPermission(context: Context, launch: (String) -> Unit) {
    if (Build.VERSION.SDK_INT < 33) return
    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    if (granted) return
    context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(ASKED_NOTIFICATIONS, true)
        .apply()
    launch(Manifest.permission.POST_NOTIFICATIONS)
}

private const val UI_PREFS = "librezam_ui"
private const val ASKED_NOTIFICATIONS = "asked_post_notifications"
