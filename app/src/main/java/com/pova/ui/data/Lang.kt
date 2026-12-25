package com.pova.ui.data

import android.content.Context
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** The languages of the app itself. The names of films, people and add-ons stay as their source wrote them. */
/* The mark before "English" keeps that word itself from being translated. */
enum class AppLanguage(val code: String, val own: String) { ENGLISH("en", "\u200BEnglish"), HINDI("hi", "हिन्दी"), TELUGU("te", "తెలుగు") }

/**
 * Turns the English texts of the app into the chosen language while they are drawn, so code can keep comparing
 * and storing the English ones. The table is assets/translations.tsv; what it does not know stays English.
 */
object Lang {
    var current by mutableStateOf(AppLanguage.ENGLISH)
        private set
    val locale: Locale get() = if (current == AppLanguage.ENGLISH) Locale.getDefault() else Locale(current.code, "IN")

    private class Template(val pattern: Regex, val order: List<Int>, val text: String, val isGenre: Boolean)
    private class Table(val exact: Map<String, String>, val anyCase: Map<String, String>, val templates: List<Template>)
    @Volatile private var table: Table? = null
    private val done = LruCache<String, String>(800)
    private val hole = Regex("""\{(\d)\}""")
    private val dot = Regex("""\s+[·•|]\s+""")

    fun use(context: Context, language: AppLanguage) {
        val rows = if (language == AppLanguage.ENGLISH) emptyList() else
            context.assets.open("translations.tsv").bufferedReader().useLines { lines -> lines.drop(1).map { it.split('\t') }.filter { it.size == 3 }.toList() }
        val pairs = rows.map { it[0] to it[language.ordinal] }
        val (templates, exact) = pairs.partition { hole.containsMatchIn(it.first) }
        table = Table(
            exact.toMap(), exact.associate { it.first.lowercase() to it.second },
            // The most specific one first: "{0} films fit" before "{0} {1}".
            templates.sortedByDescending { it.first.replace(hole, "").length }.map { (from, to) ->
                // "2 of 3" is about numbers. Anything longer, such as "North of Noon", is somebody's title.
                val value = if (from.startsWith("{0} of {1}")) """(\d+)""" else """((?:(?!\s[·•|]\s).)+?)"""
                Template(Regex(from.split(hole).joinToString(value) { Regex.escape(it) }), hole.findAll(from).map { it.groupValues[1].toInt() }.toList(), to, from.startsWith("You often watch"))
            },
        )
        done.evictAll()
        current = language
    }

    fun t(text: String): String {
        val words = table
        if (current == AppLanguage.ENGLISH || words == null || text.length > 400 || text.none { it in 'A'..'Z' || it in 'a'..'z' }) return text
        done.get(text)?.let { return it }
        return (words.find(text) ?: words.pieces(text) ?: text).also { done.put(text, it) }
    }

    private fun Table.find(text: String): String? {
        val bare = text.trim()
        val found = exact[bare] ?: anyCase[bare.lowercase()] ?: templates.firstNotNullOfOrNull { template ->
            template.pattern.matchEntire(bare)?.let { match ->
                hole.replace(template.text) { part ->
                    val value = match.groupValues[template.order.indexOf(part.groupValues[1].toInt()) + 1]
                    // Only genres are words here; anything else is the name of something.
                    if (template.isGenre) exact[value] ?: value else value
                }
            }
        } ?: return null
        return if (bare.length == text.length) found else text.replace(bare, found)
    }

    /** "Season 2 · Episode 4" and other lines made of parts. */
    private fun Table.pieces(text: String): String? {
        val dots = dot.findAll(text).map { it.value }.toList()
        if (dots.isEmpty()) return null
        val parts = text.split(dot)
        val turned = parts.map { find(it) ?: it }
        if (turned == parts) return null
        return turned.reduceIndexed { index, line, part -> line + dots[index - 1] + part }
    }
}
