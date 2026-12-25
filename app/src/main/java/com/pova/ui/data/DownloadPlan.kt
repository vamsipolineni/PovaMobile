package com.pova.ui.data

/** One byte range of a file. [next] is the first byte still missing; [end] is inclusive. */
data class DownloadPart(val start: Long, val end: Long, val next: Long = start) {
    val isDone: Boolean get() = next > end
    val received: Long get() = (next - start).coerceAtLeast(0L)
}

/** Splits a download into ranges and remembers how far each one got, so a pause loses nothing. */
object DownloadPlan {
    fun split(total: Long, count: Int): List<DownloadPart> {
        require(total > 0L && count > 0)
        val size = (total + count - 1) / count
        return (0 until count).mapNotNull { i ->
            val start = i * size
            if (start >= total) null else DownloadPart(start, minOf(total, start + size) - 1)
        }
    }

    fun encode(parts: List<DownloadPart>): String =
        parts.joinToString(";") { "${it.start},${it.end},${it.next}" }

    /** The saved plan, or null when it is damaged or was made for a file of another size. */
    fun decode(raw: String, total: Long): List<DownloadPart>? {
        if (raw.isBlank()) return null
        val parts = raw.split(';').map { chunk ->
            val n = chunk.split(',').map { it.toLongOrNull() ?: return null }
            if (n.size != 3) return null
            DownloadPart(n[0], n[1], n[2])
        }
        var expected = 0L
        for (p in parts) {
            if (p.start != expected || p.end < p.start || p.next !in p.start..p.end + 1) return null
            expected = p.end + 1
        }
        return parts.takeIf { expected == total }
    }

    fun received(parts: List<DownloadPart>): Long = parts.sumOf { it.received }
}
