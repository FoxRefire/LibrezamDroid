package dev.librezam.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class CoreTest {
    @Test
    fun wavHeaderMatchesPcm16Mono() {
        val wav = pcm16LeToWav(byteArrayOf(1, 2, 3, 4), sampleRate = 44100)
        assertEquals(48, wav.size)
        assertEquals("RIFF", wav.decodeAscii(0, 4))
        assertEquals("WAVE", wav.decodeAscii(8, 4))
        assertEquals("data", wav.decodeAscii(36, 4))
        assertEquals(44100, wav.leInt(24))
        assertEquals(4, wav.leInt(40))
        assertEquals(1, wav[44].toInt())
    }

    @Test
    fun fallbackDurationStaysUniqueAndInsideRange() {
        assertEquals(3600, FallbackRules.unique(3500, setOf(3500)))
        assertEquals(13000, FallbackRules.snap(20000))
        assertEquals(1500, FallbackRules.snap(10))
        val added = FallbackRules.suggestNew(listOf(3500, 7200, 12000))
        assertTrue(added in 1500..13000)
        assertTrue(added !in setOf(3500, 7200, 12000))
    }

    @Test
    fun backendOrderMovesAndKeepsAtLeastOne() {
        val rule = FallbackRule(3500, listOf("shazam", "tencent"))
        assertEquals(listOf("tencent", "shazam"), rule.move("shazam", 1).backends)
        assertEquals(listOf("shazam"), rule.toggle("tencent").backends)
        assertEquals(listOf("shazam"), FallbackRule(3500, listOf("shazam")).toggle("shazam").backends)
    }

    @Test
    fun historySortMatchesTheExtension() {
        val items = listOf(
            Track("Beta", "Zed", timestamp = 20),
            Track("alpha", "Amy", timestamp = 10),
            Track("Beta", "Amy", timestamp = 30),
        )
        val byDate = sortHistory(items, HistorySort.initial)
        assertEquals(listOf(30L, 20L, 10L), byDate.map { it.timestamp })
        val byTitle = sortHistory(items, HistorySort.initial.toggle(SortField.Title))
        assertEquals(listOf("alpha", "Beta", "Beta"), byTitle.map { it.title })
        val flipped = HistorySort(SortField.Title, ascending = true).toggle(SortField.Title)
        assertFalse(flipped.ascending)
        val saved = upsertHistory(items, Track("alpha", "Amy", timestamp = 40))
        assertEquals(1, saved.count { it.title == "alpha" && it.artist == "Amy" })
        assertEquals(40L, saved.last { it.title == "alpha" }.timestamp)
    }

    @Test
    fun csvEscapesQuotes() {
        val csv = historiesCsv(listOf(Track("A \"Live\"", "B", album = "C", timestamp = 0)))
        assertTrue(csv.startsWith("Title,Artist,Album,Timestamp\n"))
        assertTrue(csv.contains("\"A \"\"Live\"\"\""))
    }

    @Test
    fun defaultAuddAndNeteaseCredentialsAreSent() {
        val json = recognitionOptions(LibrezamData(), ShazamLocale("en", "US", "Europe/Paris"))
        assertTrue(json.contains("\"api_token\":\"test\""))
        assertTrue(json.contains("https://ncm-recognizer-proxy-0vx43g2d4hq2.foxrefire.deno.net/api"))
        val cleared = recognitionOptions(
            LibrezamData(auddToken = " ", neteaseProxyUrl = ""),
            ShazamLocale("en", "US", "Europe/Paris"),
        )
        assertFalse(cleared.contains("api_token"))
        assertFalse(cleared.contains("netease"))
    }

    @Test
    fun neteaseCoverUsesHttps() {
        val track = parseRecognitionJson(
            """
            {"title":"raspberry cube","artist":"松下","album":"ラズベリーキューブ ボーカルアルバム","art":"http://p1.music.126.net/dZDmHLblpbUOAUMcU-uOWw==/109951163578275335.jpg","backend":"netease"}
            """.trimIndent(),
            7200,
        )
        assertEquals(
            "https://p1.music.126.net/dZDmHLblpbUOAUMcU-uOWw==/109951163578275335.jpg",
            track.art,
        )
        val kugou = parseRecognitionJson(
            """
            {"title":"true my heart","artist":"赤﨑千夏","art":"http://imge.kugou.com/stdmusic/400/20171204/20171204172130106072.jpg","backend":"kugou"}
            """.trimIndent(),
            7200,
        )
        assertEquals(
            "https://imge.kugou.com/stdmusic/400/20171204/20171204172130106072.jpg",
            kugou.art,
        )
        val other = parseRecognitionJson(
            """{"title":"Song","artist":"Artist","art":"http://images.example/cover.jpg"}""",
            1000,
        )
        assertEquals("http://images.example/cover.jpg", other.art)
    }

    @Test
    fun optionsOmitMissingCredentials() {
        val device = ShazamLocale("ja", "JP", "Asia/Tokyo")
        val json = Json.parseToJsonElement(
            recognitionOptions(
                LibrezamData(
                    auddToken = "token",
                    acrHost = "host",
                    acrKey = "key",
                    acrSecret = "secret",
                    acrUseDefaultCredential = true,
                    tencentMode = "humming",
                    neteaseProxyUrl = " https://example.test/fp ",
                ),
                device,
            ),
        ).jsonObject
        assertEquals("ja", json["shazam"]!!.jsonObject["language"]!!.toString().trim('"'))
        assertTrue(json.containsKey("audd"))
        assertFalse(json.containsKey("acr"))
        assertEquals("humming", json["tencent"]!!.jsonObject["mode"]!!.toString().trim('"'))
        assertTrue(json.containsKey("netease"))
        val withAcr = recognitionOptions(
            LibrezamData(
                acrHost = "identify.example",
                acrKey = "key",
                acrSecret = "secret",
                acrUseDefaultCredential = false,
                acrMode = "original",
            ),
            device,
        )
        assertTrue(withAcr.contains("identify.example"))
        assertTrue(withAcr.contains("\"mode\":\"original\""))
    }

    @Test
    fun backupRoundTripKeepsExtensionShape() {
        val original = LibrezamData(
            auddToken = "keep",
            histories = listOf(Track("Song", "Artist", album = "Album", timestamp = 5, links = mapOf("spotify" to "https://open.spotify.com/track/abc"))),
            noDoubleHosts = listOf("soundcloud.com"),
        )
        val exported = original.exportJson("2026-12-11T00:00:00Z")
        assertFalse(exported.contains("\"sk\""))
        assertTrue(exported.contains("\"version\": \"1.0\""))
        val preview = previewBackup(exported)
        assertEquals("2026-12-11T00:00:00Z", preview.exportedAt)
        assertEquals(1, preview.historyCount)
        val restored = LibrezamData(auddToken = "old", shazamLanguage = "ja").overlay(parseBackup(exported))
        assertEquals("keep", restored.auddToken)
        assertEquals("", restored.shazamLanguage)
        assertEquals("https://open.spotify.com/track/abc", restored.histories.single().links["spotify"])
        assertEquals(listOf("soundcloud.com"), restored.noDoubleHosts)
        val partial = """
            {"_metadata":{"version":"1.0","exportDate":"2026-12-11T00:00:00Z"},"auddToken":"from-extension"}
        """.trimIndent()
        val kept = LibrezamData(shazamLanguage = "ja", neteaseProxyUrl = "https://proxy.example").overlay(parseBackup(partial))
        assertEquals("from-extension", kept.auddToken)
        assertEquals("ja", kept.shazamLanguage)
        assertEquals("https://proxy.example", kept.neteaseProxyUrl)
    }

    @Test
    fun importRejectsAFileWithoutMetadata() {
        var failed = false
        try {
            parseBackup("""{"histories":[]}""")
        } catch (_: BackupFormatException) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun storePersistsAcrossInstances() {
        val dir = Files.createTempDirectory("librezam").toFile()
        val file = dir.resolve("librezam.json")
        LibrezamStore(file).update { it.copy(auddToken = "saved", language = "ja") }
        assertEquals("saved", LibrezamStore(file).data.value.auddToken)
        assertEquals("ja", LibrezamStore(file).data.value.language)
    }

    @Test
    fun spotifyUriFollowsTheExtension() {
        assertEquals("spotify:track:abc", spotifyAppUri("https://open.spotify.com/track/abc?si=1"))
        assertEquals("spotify:search:song", spotifyAppUri("https://open.spotify.com/search/song"))
        assertNull(spotifyAppUri("https://example.com/track/abc"))
    }

    @Test
    fun providersAreCappedAtFive() {
        val selected = StreamingCatalog.sanitize(
            listOf("spotify", "spotify", "nope", "apple", "deezer", "youtube", "tidal", "kkbox"),
        )
        assertEquals(listOf("spotify", "apple", "deezer", "youtube", "tidal"), selected)
        val track = Track("Title", "Artist", links = mapOf("spotify" to "https://open.spotify.com/search/x", "tidal" to ""))
        assertEquals(listOf("spotify"), visibleLinks(track, selected).map { it.first.key })
    }

    private fun ByteArray.decodeAscii(offset: Int, length: Int) =
        String(copyOfRange(offset, offset + length), Charsets.US_ASCII)

    private fun ByteArray.leInt(offset: Int): Int =
        (this[offset].toInt() and 0xff) or
            ((this[offset + 1].toInt() and 0xff) shl 8) or
            ((this[offset + 2].toInt() and 0xff) shl 16) or
            ((this[offset + 3].toInt() and 0xff) shl 24)
}
