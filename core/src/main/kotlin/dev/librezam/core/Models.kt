package dev.librezam.core

enum class SortField { Title, Artist, Date }

data class HistorySort(val field: SortField, val ascending: Boolean) {
    fun toggle(next: SortField): HistorySort =
        if (field == next) copy(ascending = !ascending) else HistorySort(next, ascending = true)

    companion object {
        val initial = HistorySort(SortField.Date, ascending = false)
    }
}

data class Track(
    val title: String,
    val artist: String,
    val album: String = "",
    val art: String = "",
    val backend: String = "",
    val timestamp: Long = 0L,
    val links: Map<String, String> = emptyMap(),
    val clipMs: Int? = null,
)

data class FallbackRule(
    val durationMs: Int,
    val backends: List<String>,
)

data class ShazamLocale(
    val language: String,
    val country: String,
    val timezone: String,
)

data class StreamingProvider(
    val key: String,
    val name: String,
)

data class LibrezamData(
    val fallbackRules: List<FallbackRule> = FallbackRules.default,
    val histories: List<Track> = emptyList(),
    val auddToken: String = DEFAULT_AUDD_TOKEN,
    val acrHost: String = "",
    val acrKey: String = "",
    val acrSecret: String = "",
    val acrUseDefaultCredential: Boolean = true,
    val acrMode: String = "both",
    val tencentMode: String = "both",
    val selectedProviders: List<String> = StreamingCatalog.defaultSelected,
    val spotifyOpenMode: String = "app",
    val language: String = "auto",
    val shazamLanguage: String = "",
    val shazamCountry: String = "",
    val shazamTimezone: String = "",
    val neteaseProxyUrl: String = DEFAULT_NETEASE_PROXY,
    val isRecordAnotherTab: Boolean = false,
    val bgImage: String = """url("/images/background-2.jpg")""",
    val enableExperimentalFix: Boolean = false,
    val noDoubleHosts: List<String> = listOf("soundcloud.com"),
    val noAppendHosts: List<String> = listOf("osu.ppy.sh"),
    val corsHosts: List<String> = listOf("radio.garden"),
    val captureMethod: String = "contentScript",
    val showAutomaticRecognitionNotifications: Boolean = true,
    val uiStyle: String = "classic",
) {
    companion object {
        const val DEFAULT_AUDD_TOKEN = "test"
        const val DEFAULT_NETEASE_PROXY =
            "https://ncm-recognizer-proxy-0vx43g2d4hq2.foxrefire.deno.net/api"
    }
}

data class BackupPreview(
    val exportedAt: String,
    val historyCount: Int,
)

class BackupFormatException : Exception()
