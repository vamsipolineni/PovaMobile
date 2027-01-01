package com.pova.ui.data

/** A programme that happens while it is shown: a match, a concert, an evening of awards. */
enum class EventKind(val label: String) { SPORT("Sport"), CONCERT("Concert"), SPECIAL("Special") }

class LiveEvent(val channel: LiveChannel, val programme: Programme, val kind: EventKind)

/** Finds events in what a guide says. It would rather miss one than call an old film an event. */
object LiveEvents {
    private val old = Regex("""(?i)\b(?:highlights?|re-?runs?|repeats?|replays?|classics?|re-?caps?|best of|archives?|encore|previews?|build-?up|magazine|documentary|review|reaction|talk|news|making of|countdown to|greatest|rewind|delayed|re-?live|flashback)\b|\(R\)""")
    private val against = Regex("""(?i)\S\s+(?:vs?\.?|versus)\s+\S""")
    private val live = Regex("""(?i)^\s*live\s*[:\-–|]|[(\[]\s*live\s*[)\]]|\blive\s*$|^\s*live\s+(?:cricket|football|soccer|tennis|kabaddi|hockey|basketball|boxing|wrestling|rugby|golf|athletics|badminton|motogp|f1|formula)\b""")
    private val concert = Regex("""(?i)\b(?:concert|live in concert|unplugged|music festival|symphony|philharmonic)\b""")
    private val special = Regex("""(?i)\b(?:awards?|ceremony|gala|royal wedding|coronation|inauguration|parade|telethon|opening night|new year'?s eve|eurovision|grand finale)\b""")
    private val sports = listOf(
        "sport", "football", "soccer", "cricket", "tennis", "basketball", "baseball", "hockey", "rugby", "golf", "boxing", "wrestling", "kabaddi", "badminton",
        "athletics", "motorsport", "motor racing", "racing", "cycling", "volleyball", "martial arts", "swimming", "खेल", "క్రీడ",
    )

    /** [isLive] is what the guide says itself. */
    fun kindOf(title: String, categories: List<String>, isLive: Boolean): EventKind? {
        if (old.containsMatchIn(title)) return null
        val kinds = categories.map { it.trim().lowercase() }
        if (kinds.any { "news" in it || "documentary" in it || "movie" in it || "film" in it || it == "series" || "drama" in it }) return null
        val now = isLive || live.containsMatchIn(title)
        val isSport = kinds.any { kind -> sports.any { it in kind } }
        return when {
            isSport && (now || against.containsMatchIn(title) || kinds.any { it == "sports event" || it == "sport event" }) -> EventKind.SPORT
            now && against.containsMatchIn(title) -> EventKind.SPORT
            concert.containsMatchIn(title) || kinds.any { "concert" in it || it == "live music" } -> EventKind.CONCERT
            now && kinds.any { "music" in it } -> EventKind.CONCERT
            special.containsMatchIn(title) && (now || kinds.isEmpty() || kinds.any { "special" in it || "event" in it || "award" in it || "entertainment" in it || "show" in it }) -> EventKind.SPECIAL
            now && kinds.any { "special" in it || "event" in it } -> EventKind.SPECIAL
            else -> null
        }
    }
}
