package com.pova.ui.data

import java.text.Normalizer

private val accents = Regex("[\\u0300-\\u036f]+")
private val marks = Regex("""[^\p{L}\p{M}\p{N}]+""")
private val fillers = setOf("a", "an", "the", "of", "in", "on", "at", "and", "to", "for", "is", "s")
// The same names are compared again for every letter that is typed.
private val folded = java.util.concurrent.ConcurrentHashMap<String, String>()

/** Small letters without accents, dashes, colons or double spaces. */
internal fun foldedName(text: String): String = folded.getOrPut(text) {
    if (folded.size > 12_000) folded.clear()
    Normalizer.normalize(text.lowercase().replace("&", " and ").replace("'", "").replace("’", ""), Normalizer.Form.NFD).replace(accents, "").replace(marks, " ").trim()
}

private fun words(plain: String) = plain.split(' ').filter { it.isNotEmpty() }.let { all -> all.filter { it !in fillers }.ifEmpty { all } }

/** How well names fit what was typed. */
internal class SearchMatch(typed: String) {
    private val plain = foldedName(typed)
    private val tight = plain.replace(" ", "")
    private val wanted = words(plain)

    /** The part of the typed words that is in the name. A word may still be half typed. */
    fun share(name: String): Float {
        if (wanted.isEmpty()) return 0f
        val there = words(foldedName(name))
        return wanted.count { word -> there.any { it == word || word.length >= 3 && it.startsWith(word) } } / wanted.size.toFloat()
    }

    /** 0 is the name itself, and higher is further away. [NOT_LIKE_IT] has too little in common. */
    fun distance(name: String): Int {
        val own = foldedName(name)
        val ownTight = own.replace(" ", "")
        return when {
            tight.isEmpty() -> if (name.contains(plain, true)) 0 else NOT_LIKE_IT
            ownTight == tight -> 0
            own.startsWith(plain) || ownTight.startsWith(tight) -> 1
            own.contains(plain) || tight.length >= 4 && ownTight.contains(tight) -> 2
            else -> share(name).let { if (it >= 1f) 3 else if (it >= 0.6f && wanted.size > 1) 4 else NOT_LIKE_IT }
        }
    }

    companion object {
        const val NOT_LIKE_IT = 5

        /** Some add-ons answer every search with their usual list. A long answer without one fitting name is such a list. */
        fun isAnswer(typed: String, found: List<CatalogItem>): Boolean {
            val match = SearchMatch(typed)
            return found.size <= 3 || found.any { match.distance(it.title) < NOT_LIKE_IT || match.share(it.title) > 0f }
        }

        /** What of an answer is worth showing. A usual list may hold a fitting title by chance: then only that one is taken from it. */
        fun answers(typed: String, found: List<CatalogItem>): List<CatalogItem> {
            if (!isAnswer(typed, found)) return emptyList()
            if (found.size <= 3) return found
            val match = SearchMatch(typed)
            val alike = found.filter { match.distance(it.title) < NOT_LIKE_IT || match.share(it.title) > 0f }
            // Where many names fit, the others are the same titles under another name.
            return if (alike.size * 3 >= found.size) found else alike
        }

        /** What to ask when nothing was found: first without the small words, then with fewer and fewer. */
        fun shorter(typed: String): List<String> {
            val plain = foldedName(typed)
            val main = words(plain)
            return (listOf(plain, main.joinToString(" ")) + (main.size - 1 downTo 1).map { main.take(it).joinToString(" ") }.filter { it.length >= 4 })
                .distinct().filter { it.isNotBlank() && !it.equals(typed.trim(), true) }.take(3)
        }
    }
}
