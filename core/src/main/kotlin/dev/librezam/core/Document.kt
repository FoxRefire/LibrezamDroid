package dev.librezam.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

private val prettyJson = Json { prettyPrint = true }

private val linkKeys = StreamingCatalog.all.map { it.key }.toSet()

private val modes = setOf("original", "humming", "both")

fun normalizeMode(mode: String): String = if (mode in modes) mode else "both"

fun parseBackup(text: String): JsonObject {
    val element = try {
        Json.parseToJsonElement(text)
    } catch (_: Exception) {
        throw BackupFormatException()
    }
    val obj = element as? JsonObject ?: throw BackupFormatException()
    val meta = obj["_metadata"] as? JsonObject ?: throw BackupFormatException()
    val version = (meta["version"] as? JsonPrimitive)?.contentOrNull
    if (version.isNullOrBlank()) throw BackupFormatException()
    return obj
}

fun previewBackup(text: String): BackupPreview {
    val obj = parseBackup(text)
    val meta = obj["_metadata"] as? JsonObject
    val date = (meta?.get("exportDate") as? JsonPrimitive)?.contentOrNull.orEmpty()
    val count = (obj["histories"] as? JsonArray)?.size ?: 0
    return BackupPreview(date, count)
}

fun LibrezamData.overlay(incoming: JsonObject): LibrezamData {
    var data = this
    if ("fallbackRules" in incoming) data = data.copy(fallbackRules = parseRules(incoming["fallbackRules"]))
    if ("histories" in incoming) data = data.copy(histories = parseHistories(incoming["histories"]))
    if ("auddToken" in incoming) data = data.copy(auddToken = incoming.string("auddToken"))
    if ("acrHost" in incoming) data = data.copy(acrHost = incoming.string("acrHost"))
    if ("acrKey" in incoming) data = data.copy(acrKey = incoming.string("acrKey"))
    if ("acrSecret" in incoming) data = data.copy(acrSecret = incoming.string("acrSecret"))
    if ("acrIsUseDefaultCredential" in incoming) {
        data = data.copy(acrUseDefaultCredential = incoming.bool("acrIsUseDefaultCredential", data.acrUseDefaultCredential))
    }
    if ("acrMode" in incoming) data = data.copy(acrMode = normalizeMode(incoming.string("acrMode")))
    if ("tencentMode" in incoming) data = data.copy(tencentMode = normalizeMode(incoming.string("tencentMode")))
    if ("selectedStreamingProviders" in incoming) {
        data = data.copy(selectedProviders = StreamingCatalog.sanitize(incoming.stringList("selectedStreamingProviders")))
    }
    if ("spotifyOpenMode" in incoming) {
        val mode = incoming.string("spotifyOpenMode")
        data = data.copy(spotifyOpenMode = if (mode == "browser") "browser" else "app")
    }
    if ("language" in incoming) data = data.copy(language = incoming.string("language").ifBlank { "auto" })
    if ("shazamLanguage" in incoming) data = data.copy(shazamLanguage = incoming.string("shazamLanguage"))
    if ("shazamCountry" in incoming) data = data.copy(shazamCountry = incoming.string("shazamCountry"))
    if ("shazamTimezone" in incoming) data = data.copy(shazamTimezone = incoming.string("shazamTimezone"))
    if ("neteaseProxyUrl" in incoming) data = data.copy(neteaseProxyUrl = incoming.string("neteaseProxyUrl"))
    if ("isRecordAnotherTab" in incoming) data = data.copy(isRecordAnotherTab = incoming.bool("isRecordAnotherTab", false))
    if ("bgImage" in incoming) data = data.copy(bgImage = incoming.string("bgImage"))
    if ("enableExperimentalFix" in incoming) {
        data = data.copy(enableExperimentalFix = incoming.bool("enableExperimentalFix", false))
    }
    if ("noDoubleHosts" in incoming) data = data.copy(noDoubleHosts = incoming.stringList("noDoubleHosts"))
    if ("noAppendHosts" in incoming) data = data.copy(noAppendHosts = incoming.stringList("noAppendHosts"))
    if ("corsHosts" in incoming) data = data.copy(corsHosts = incoming.stringList("corsHosts"))
    if ("captureMethod" in incoming) data = data.copy(captureMethod = incoming.string("captureMethod"))
    if ("showAutomaticRecognitionNotifications" in incoming) {
        data = data.copy(
            showAutomaticRecognitionNotifications = incoming.bool("showAutomaticRecognitionNotifications", true),
        )
    }
    if ("uiStyle" in incoming) data = data.copy(uiStyle = incoming.string("uiStyle"))
    return data
}

fun LibrezamData.toJsonObject(): JsonObject = buildJsonObject {
    put("isRecordAnotherTab", isRecordAnotherTab)
    put("bgImage", bgImage)
    put("fallbackRules", rulesToJson(fallbackRules))
    put("histories", buildJsonArray { histories.forEach { add(trackToJson(it)) } })
    put("auddToken", auddToken)
    put("acrHost", acrHost)
    put("acrKey", acrKey)
    put("acrSecret", acrSecret)
    put("acrIsUseDefaultCredential", acrUseDefaultCredential)
    put("acrMode", normalizeMode(acrMode))
    put("tencentMode", normalizeMode(tencentMode))
    put("selectedStreamingProviders", buildJsonArray {
        StreamingCatalog.sanitize(selectedProviders).forEach { add(JsonPrimitive(it)) }
    })
    put("enableExperimentalFix", enableExperimentalFix)
    put("noDoubleHosts", stringArray(noDoubleHosts))
    put("noAppendHosts", stringArray(noAppendHosts))
    put("corsHosts", stringArray(corsHosts))
    put("language", language.ifBlank { "auto" })
    put("captureMethod", captureMethod)
    put("showAutomaticRecognitionNotifications", showAutomaticRecognitionNotifications)
    put("spotifyOpenMode", if (spotifyOpenMode == "browser") "browser" else "app")
    put("uiStyle", uiStyle)
    put("shazamLanguage", shazamLanguage)
    put("shazamCountry", shazamCountry)
    put("shazamTimezone", shazamTimezone)
    put("neteaseProxyUrl", neteaseProxyUrl)
}

fun LibrezamData.exportJson(exportedAt: String): String {
    val document = buildJsonObject {
        toJsonObject().forEach { (key, value) -> put(key, value) }
        put("_metadata", buildJsonObject {
            put("exportDate", exportedAt)
            put("version", "1.0")
            put("description", "Librezam settings and recognition history export")
        })
    }
    return prettyJson.encodeToString(JsonElement.serializer(), document)
}

fun parseRecognitionJson(json: String, clipMs: Int): Track {
    val obj = Json.parseToJsonElement(json) as? JsonObject
        ?: throw IllegalArgumentException("Recognition result is not an object")
    return parseTrack(obj)?.copy(clipMs = clipMs)
        ?: throw IllegalArgumentException("Recognition result is empty")
}

fun recognitionOptions(data: LibrezamData, device: ShazamLocale): String {
    val document = buildJsonObject {
        put("streaming_links", true)
        put("include_raw", false)
        put("shazam", buildJsonObject {
            put("language", data.shazamLanguage.ifBlank { device.language.ifBlank { "en" } })
            put("country", data.shazamCountry.ifBlank { device.country.ifBlank { "US" } })
            put("timezone", data.shazamTimezone.ifBlank { device.timezone.ifBlank { "Europe/Paris" } })
        })
        if (data.auddToken.isNotBlank()) {
            put("audd", buildJsonObject { put("api_token", data.auddToken) })
        }
        val acrReady = !data.acrUseDefaultCredential &&
            data.acrHost.isNotBlank() &&
            data.acrKey.isNotBlank() &&
            data.acrSecret.isNotBlank()
        if (acrReady) {
            put("acr", buildJsonObject {
                put("host", data.acrHost.trim())
                put("access_key", data.acrKey.trim())
                put("access_secret", data.acrSecret.trim())
                put("mode", normalizeMode(data.acrMode))
            })
        }
        put("tencent", buildJsonObject { put("mode", normalizeMode(data.tencentMode)) })
        if (data.neteaseProxyUrl.isNotBlank()) {
            put("netease", buildJsonObject { put("proxy_url", data.neteaseProxyUrl.trim()) })
        }
    }
    return document.toString()
}

private fun parseRules(element: JsonElement?): List<FallbackRule> {
    val obj = element as? JsonObject ?: return FallbackRules.default
    val rules = obj.mapNotNull { (key, value) ->
        val duration = key.toIntOrNull() ?: return@mapNotNull null
        val backends = (value as? JsonArray)
            ?.mapNotNull { item -> (item as? JsonPrimitive)?.contentOrNull }
            ?.filter { it in Backends.all }
            ?.distinct()
            .orEmpty()
        if (backends.isEmpty()) null else FallbackRule(duration, backends)
    }.sortedBy { it.durationMs }
    return rules.ifEmpty { FallbackRules.default }
}

private fun parseHistories(element: JsonElement?): List<Track> {
    val array = element as? JsonArray ?: return emptyList()
    return array.mapNotNull { parseTrack(it) }
}

private fun parseTrack(element: JsonElement): Track? {
    val obj = element as? JsonObject ?: return null
    val title = obj.string("title")
    val artist = obj.string("artist")
    if (title.isBlank() && artist.isBlank()) return null
    val links = buildMap {
        for (key in linkKeys) {
            val value = obj.string(key)
            if (value.isNotBlank()) put(key, value)
        }
    }
    return Track(
        title = title,
        artist = artist,
        album = obj.string("album"),
        art = coverArt(obj.string("art")),
        backend = obj.string("backend"),
        timestamp = obj.long("timestamp"),
        links = links,
    )
}

private fun rulesToJson(rules: List<FallbackRule>): JsonObject = buildJsonObject {
    rules.sortedBy { it.durationMs }.forEach { rule ->
        put(rule.durationMs.toString(), buildJsonArray {
            rule.backends.filter { it in Backends.all }.distinct().forEach { add(JsonPrimitive(it)) }
        })
    }
}

private fun trackToJson(track: Track): JsonObject = buildJsonObject {
    put("title", track.title)
    put("artist", track.artist)
    put("album", track.album)
    put("art", track.art)
    put("backend", track.backend)
    put("timestamp", track.timestamp)
    track.links.forEach { (key, value) ->
        if (key in linkKeys && value.isNotBlank()) put(key, value)
    }
}

private fun stringArray(values: List<String>): JsonArray = buildJsonArray {
    values.forEach { add(JsonPrimitive(it)) }
}

private fun coverArt(url: String): String {
    val trimmed = url.trim()
    if (trimmed.isEmpty()) return trimmed
    val withoutScheme = when {
        trimmed.startsWith("https://", ignoreCase = true) -> trimmed.substring(8)
        trimmed.startsWith("http://", ignoreCase = true) -> trimmed.substring(7)
        else -> return trimmed
    }
    val host = withoutScheme.substringBefore('/').substringBefore('?').substringBefore('#').lowercase()
    // Netease and Kugou album art is often served over HTTP. Android blocks that cleartext request.
    val useHttps = host == "music.126.net" ||
        host.endsWith(".music.126.net") ||
        host == "imge.kugou.com" ||
        host.endsWith(".imge.kugou.com")
    return if (useHttps) "https://$withoutScheme" else trimmed
}

private fun JsonObject.string(key: String): String =
    (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

private fun JsonObject.bool(key: String, default: Boolean): Boolean =
    (this[key] as? JsonPrimitive)?.booleanOrNull ?: default

private fun JsonObject.long(key: String): Long {
    val primitive = this[key] as? JsonPrimitive ?: return 0L
    return primitive.longOrNull ?: primitive.contentOrNull?.toLongOrNull() ?: 0L
}

private fun JsonObject.stringList(key: String): List<String> =
    (this[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
