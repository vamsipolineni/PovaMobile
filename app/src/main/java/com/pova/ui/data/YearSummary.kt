package com.pova.ui.data

import com.pova.ui.data.db.WatchTimeEntity

data class Favourite(val title: String, val posterUrl: String?, val watchedMs: Long)

/** What one profile watched in a year. */
data class YearSummary(
    val year: Int,
    val watchedMs: Long,
    val titles: Int,
    /** Best first, with each genre's share of the watched time. */
    val genres: List<Pair<String, Float>>,
    val favourites: List<Favourite>,
    /** 1 to 12, or null when nothing was watched. */
    val busiestMonth: Int?,
)

fun summariseYear(rows: List<WatchTimeEntity>, profileId: String, year: Int): YearSummary {
    val mine = rows.filter { it.profileId == profileId && it.month.startsWith("$year-") }
    val total = mine.sumOf { it.watchedMs }
    val genres = mine.flatMap { row -> row.genres.split(",").filter { it.isNotBlank() }.map { it to row.watchedMs } }
        .groupBy({ it.first }, { it.second })
        .map { (genre, times) -> genre to times.sum().toFloat() / total.coerceAtLeast(1L) }
        .sortedByDescending { it.second }
    val titles = mine.groupBy { it.titleKey }.values
        .map { months -> Favourite(months.last().title, months.last().posterUrl, months.sumOf { it.watchedMs }) }
        .sortedByDescending { it.watchedMs }
    return YearSummary(
        year, total, titles.size, genres.take(4), titles.take(3),
        mine.groupBy { it.month }.maxByOrNull { (_, watched) -> watched.sumOf { it.watchedMs } }?.key?.takeLast(2)?.toIntOrNull(),
    )
}

/** "3 h 20 min", "45 min". */
fun watchedLabel(ms: Long): String {
    val minutes = ms / 60_000L
    return if (minutes >= 60) "${minutes / 60} h" + (if (minutes % 60 > 0) " ${minutes % 60} min" else "") else "$minutes min"
}
