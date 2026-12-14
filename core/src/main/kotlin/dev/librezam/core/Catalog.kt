package dev.librezam.core

import java.util.Locale
import kotlin.math.roundToInt

object Backends {
    val all = listOf("shazam", "audd", "acr", "tencent", "netease", "kugou")

    fun label(id: String): String = when (id) {
        "shazam" -> "Shazam"
        "audd" -> "AudD"
        "acr" -> "ACRCloud"
        "tencent" -> "QQ Music"
        "netease" -> "NetEase"
        "kugou" -> "Kugou"
        else -> id
    }
}

object StreamingCatalog {
    const val MAX = 5

    val all = listOf(
        StreamingProvider("apple", "Apple Music"),
        StreamingProvider("deezer", "Deezer"),
        StreamingProvider("spotify", "Spotify"),
        StreamingProvider("youtube", "YouTube"),
        StreamingProvider("youtube_music", "YouTube Music"),
        StreamingProvider("kkbox", "KKBOX"),
        StreamingProvider("soundcloud", "SoundCloud"),
        StreamingProvider("tidal", "Tidal"),
        StreamingProvider("beatport", "Beatport"),
        StreamingProvider("qq_music", "QQ Music"),
        StreamingProvider("netease_music", "Netease Music"),
        StreamingProvider("google_search", "Google Search"),
        StreamingProvider("duckduckgo_search", "DuckDuckGo Search"),
        StreamingProvider("musicbrainz", "MusicBrainz"),
        StreamingProvider("lrclib", "LRCLIB"),
    )

    val defaultSelected = listOf("apple", "deezer", "spotify", "youtube")
    private val keys = all.map { it.key }.toSet()
    val byKey = all.associateBy { it.key }

    fun sanitize(keys: List<String>): List<String> =
        keys.filter { it in this.keys }.distinct().take(MAX)
}

object FallbackRules {
    const val MIN_MS = 1500
    const val MAX_MS = 13000
    const val STEP_MS = 100

    val default = listOf(
        FallbackRule(3500, listOf("shazam")),
        FallbackRule(7200, listOf("shazam")),
        FallbackRule(12000, listOf("shazam")),
    )

    val accuracy = listOf(
        FallbackRule(3500, listOf("shazam", "tencent")),
        FallbackRule(7200, listOf("shazam")),
        FallbackRule(12000, listOf("shazam", "tencent", "kugou", "acr")),
    )

    fun snap(ms: Int): Int {
        val rounded = (ms.toDouble() / STEP_MS).roundToInt() * STEP_MS
        return rounded.coerceIn(MIN_MS, MAX_MS)
    }

    fun unique(ms: Int, taken: Set<Int>): Int {
        val start = snap(ms)
        if (start !in taken) return start
        var delta = STEP_MS
        while (delta <= MAX_MS) {
            val up = start + delta
            if (up <= MAX_MS && up !in taken) return up
            val down = start - delta
            if (down >= MIN_MS && down !in taken) return down
            delta += STEP_MS
        }
        return start
    }

    fun suggestNew(existing: List<Int>): Int {
        val base = if (existing.isEmpty()) 3500 else existing.max() + 1500
        return unique(base, existing.toSet())
    }
}

fun FallbackRule.toggle(backend: String): FallbackRule {
    if (backend !in Backends.all) return this
    if (backend in backends) {
        if (backends.size <= 1) return this
        return copy(backends = backends.filterNot { it == backend })
    }
    return copy(backends = backends + backend)
}

fun FallbackRule.move(backend: String, delta: Int): FallbackRule {
    val index = backends.indexOf(backend)
    val next = index + delta
    if (index < 0 || next !in backends.indices) return this
    val updated = backends.toMutableList()
    val item = updated.removeAt(index)
    updated.add(next, item)
    return copy(backends = updated)
}

fun formatClip(ms: Int): String = String.format(Locale.US, "%.1fs", ms / 1000.0)

fun visibleLinks(track: Track, selected: List<String>): List<Pair<StreamingProvider, String>> =
    StreamingCatalog.sanitize(selected).mapNotNull { key ->
        val provider = StreamingCatalog.byKey[key] ?: return@mapNotNull null
        val url = track.links[key]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        provider to url
    }
