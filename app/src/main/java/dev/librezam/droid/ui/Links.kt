package dev.librezam.droid.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import dev.librezam.core.spotifyAppUri
import dev.librezam.droid.R

fun providerIcon(key: String): Int = when (key) {
    "apple" -> R.drawable.provider_apple
    "deezer" -> R.drawable.provider_deezer
    "spotify" -> R.drawable.provider_spotify
    "youtube" -> R.drawable.provider_youtube
    "youtube_music" -> R.drawable.provider_youtube_music
    "kkbox" -> R.drawable.provider_kkbox
    "soundcloud" -> R.drawable.provider_soundcloud
    "tidal" -> R.drawable.provider_tidal
    "beatport" -> R.drawable.provider_beatport
    "qq_music" -> R.drawable.provider_qq_music
    "netease_music" -> R.drawable.provider_netease_music
    "google_search" -> R.drawable.provider_google_search
    "duckduckgo_search" -> R.drawable.provider_duckduckgo_search
    "musicbrainz" -> R.drawable.provider_musicbrainz
    "lrclib" -> R.drawable.provider_lrclib
    else -> R.drawable.ic_librezam
}

fun openStreamingLink(context: Context, key: String, url: String, spotifyMode: String) {
    val appUri = if (key == "spotify" && spotifyMode == "app") spotifyAppUri(url) else null
    if (appUri != null && startView(context, appUri)) return
    startView(context, url)
}

private fun startView(context: Context, url: String): Boolean {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
