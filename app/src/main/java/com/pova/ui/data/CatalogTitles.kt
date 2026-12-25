package com.pova.ui.data

/** "Add-on · Popular Movies": names the type when the catalog itself does not. */
fun catalogRowTitle(addonName: String, catName: String, catType: String): String {
    val rawName = catName.trim().ifBlank { catType.replaceFirstChar { it.uppercase() } }
    val lower = rawName.lowercase()
    val typeWord = when (catType.lowercase()) {
        "movie", "movies", "film" -> "Movies"
        "series", "show", "shows" -> "Series"
        "anime" -> "Anime"
        "tv", "channel", "channels" -> "Channels"
        "podcast", "podcasts" -> "Podcasts"
        else -> catType.trim().replaceFirstChar { it.uppercase() }
    }
    val alreadyTyped = when (catType.lowercase()) {
        "movie", "movies", "film" -> listOf("movie", "movies", "film", "films").any { lower.contains(it) }
        "series", "show", "shows" -> listOf("series", "show", "shows", "tv", "drama", "season").any { lower.contains(it) }
        "anime" -> lower.contains("anime")
        "tv", "channel", "channels" -> listOf("channel", "tv", "live").any { lower.contains(it) }
        else -> lower.contains(typeWord.lowercase())
    }
    val displayCat = if (alreadyTyped || typeWord.isBlank()) rawName else "$rawName $typeWord"
    return if (displayCat.contains(addonName, ignoreCase = true)) {
        displayCat
    } else {
        "$addonName · $displayCat"
    }
}
