package dev.librezam.core

import java.net.URI

fun pcm16LeToWav(pcm: ByteArray, sampleRate: Int, channels: Int = 1): ByteArray {
    val even = if (pcm.size % 2 == 0) pcm else pcm.copyOf(pcm.size - 1)
    val bitsPerSample = 16
    val byteRate = sampleRate * channels * bitsPerSample / 8
    val blockAlign = channels * bitsPerSample / 8
    val dataSize = even.size
    val out = ByteArray(44 + dataSize)
    writeAscii(out, 0, "RIFF")
    writeInt(out, 4, 36 + dataSize)
    writeAscii(out, 8, "WAVE")
    writeAscii(out, 12, "fmt ")
    writeInt(out, 16, 16)
    writeShort(out, 20, 1)
    writeShort(out, 22, channels)
    writeInt(out, 24, sampleRate)
    writeInt(out, 28, byteRate)
    writeShort(out, 32, blockAlign)
    writeShort(out, 34, bitsPerSample)
    writeAscii(out, 36, "data")
    writeInt(out, 40, dataSize)
    even.copyInto(out, 44)
    return out
}

fun spotifyAppUri(link: String): String? {
    val uri = try {
        URI(link)
    } catch (_: Exception) {
        return null
    }
    val host = uri.host ?: return null
    if (!host.equals("open.spotify.com", ignoreCase = true)) return null
    val parts = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
    if (parts.size < 2) return null
    val type = parts[0]
    val rest = parts.drop(1)
    return when (type) {
        "search" -> "spotify:search:${rest.joinToString("/")}"
        "track", "album", "artist", "playlist", "episode", "show" -> "spotify:$type:${rest[0]}"
        else -> null
    }
}

private fun writeAscii(target: ByteArray, offset: Int, value: String) {
    value.toByteArray(Charsets.US_ASCII).copyInto(target, offset)
}

private fun writeInt(target: ByteArray, offset: Int, value: Int) {
    target[offset] = value.toByte()
    target[offset + 1] = (value ushr 8).toByte()
    target[offset + 2] = (value ushr 16).toByte()
    target[offset + 3] = (value ushr 24).toByte()
}

private fun writeShort(target: ByteArray, offset: Int, value: Int) {
    target[offset] = value.toByte()
    target[offset + 1] = (value ushr 8).toByte()
}
