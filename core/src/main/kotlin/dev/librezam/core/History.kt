package dev.librezam.core

import java.text.Collator

fun upsertHistory(items: List<Track>, track: Track): List<Track> =
    items.filterNot { it.title == track.title && it.artist == track.artist } + track

fun removeHistory(items: List<Track>, track: Track): List<Track> =
    items.filterNot {
        it.title == track.title && it.artist == track.artist && it.timestamp == track.timestamp
    }

fun sortHistory(
    items: List<Track>,
    sort: HistorySort,
    collator: Collator = Collator.getInstance(),
): List<Track> {
    val sorted = items.sortedWith { left, right ->
        when (sort.field) {
            SortField.Title -> collator.compare(left.title, right.title)
            SortField.Artist -> collator.compare(left.artist, right.artist)
            SortField.Date -> left.timestamp.compareTo(right.timestamp)
        }
    }
    return if (sort.ascending) sorted else sorted.reversed()
}

fun historiesCsv(items: List<Track>): String {
    val builder = StringBuilder("Title,Artist,Album,Timestamp\n")
    for (item in items) {
        val stamp = if (item.timestamp <= 0L) "" else java.time.Instant.ofEpochMilli(item.timestamp).toString()
        builder.append(csvCell(item.title)).append(',')
            .append(csvCell(item.artist)).append(',')
            .append(csvCell(item.album)).append(',')
            .append(csvCell(stamp)).append('\n')
    }
    return builder.toString()
}

private fun csvCell(value: String): String = "\"" + value.replace("\"", "\"\"") + "\""
