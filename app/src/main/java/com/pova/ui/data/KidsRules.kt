package com.pova.ui.data

import java.security.MessageDigest
import java.security.SecureRandom

/** Decides what a kids profile may see. Without a sign that something is for children, it stays hidden. */
object KidsRules {
    private val childRatings = setOf("G", "PG", "TV-Y", "TV-Y7", "TV-Y7-FV", "TV-G", "TV-PG", "U", "UA 7+", "U/A 7+", "0", "0+", "6", "6+", "7", "7+", "AL", "L")
    private val otherRatings = setOf("PG-13", "R", "NC-17", "TV-14", "TV-MA", "A", "S", "UA", "U/A", "UA 13+", "U/A 13+", "UA 16+", "U/A 16+", "X", "M", "MA15+", "R18+")
    private val childGenres = setOf("family", "kids", "children", "children's")
    private val otherGenres = setOf("horror", "thriller", "crime", "war", "adult", "erotic", "reality", "reality-tv", "talk-show", "talk", "news", "romance")

    private fun ratingOf(item: CatalogItem) = item.certification.trim().uppercase()

    /** A rating for an older audience, or one this does not know but that names a higher age. */
    fun isRatedOlder(item: CatalogItem): Boolean {
        val rating = ratingOf(item)
        if (rating.isBlank() || rating in childRatings) return false
        return rating in otherRatings || (Regex("\\d+").find(rating)?.value?.toIntOrNull() ?: 0) > 7
    }

    fun allows(item: CatalogItem, allowedKeys: Set<String> = emptySet()): Boolean {
        if ("${item.type}:${item.id}" in allowedKeys) return true
        if (isRatedOlder(item)) return false
        if (ratingOf(item) in childRatings) return true
        val genres = item.genres.map { it.trim().lowercase() }
        return genres.any { it in childGenres } && genres.none { it in otherGenres }
    }
}

/** The four digits that lead out of a kids profile. Only a salted hash is kept. */
class PinLock(private val storage: PovaStorage, private val now: () -> Long = System::currentTimeMillis) {
    val isSet: Boolean get() = storage.getString(KEY, "").isNotBlank()

    /** How long to wait after too many wrong tries. */
    val waitMs: Long get() = ((storage.getString(UNTIL, "0").toLongOrNull() ?: 0L) - now()).coerceIn(0L, WAIT_MS)

    fun set(pin: String) {
        require(isPin(pin))
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        storage.saveString(KEY, salt + ":" + hash(salt, pin))
        storage.saveString(MISSES, "0")
    }

    fun opens(pin: String): Boolean {
        if (waitMs > 0L) return false
        val (salt, saved) = storage.getString(KEY, "").split(':').takeIf { it.size == 2 } ?: return true
        val right = MessageDigest.isEqual(hash(salt, pin).toByteArray(), saved.toByteArray())
        val misses = if (right) 0 else (storage.getString(MISSES, "0").toIntOrNull() ?: 0) + 1
        if (misses >= TRIES) storage.saveString(UNTIL, (now() + WAIT_MS).toString())
        storage.saveString(MISSES, (misses % TRIES).toString())
        return right
    }

    private fun hash(salt: String, pin: String): String {
        var bytes = (salt + pin).toByteArray()
        val digest = MessageDigest.getInstance("SHA-256")
        repeat(2_000) { bytes = digest.digest(bytes) }
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val KEY = "kids_pin"
        private const val MISSES = "kids_pin_misses"
        private const val UNTIL = "kids_pin_until"
        private const val TRIES = 5
        private const val WAIT_MS = 30_000L
        /** Never part of a backup file. */
        val secrets = setOf(KEY, MISSES, UNTIL)
        fun isPin(text: String) = text.length == 4 && text.all { it in '0'..'9' }
    }
}
