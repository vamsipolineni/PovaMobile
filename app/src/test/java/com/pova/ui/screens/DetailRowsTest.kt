package com.pova.ui.screens

import com.pova.ui.data.CatalogItem
import com.pova.ui.data.FullMeta
import com.pova.ui.data.TitleFacts
import org.junit.Assert.assertEquals
import org.junit.Test

class DetailRowsTest {
    private val film = CatalogItem(
        id = "tt1", type = "movie", title = "Glass Reef", posterUrl = null, backgroundUrl = null, description = "", year = "2024", rating = "",
        genres = listOf("Thriller"), addonName = "Test", addonBaseUrl = "",
    )
    private fun rows(item: CatalogItem, meta: FullMeta? = null, facts: TitleFacts = TitleFacts()) =
        detailRows(item, meta, facts, "", 0, 0).associate { it.label to it.value }

    @Test fun emptyWordsAreLeftOut() =
        assertEquals(mapOf("Release Info" to "2024", "Genres" to "Thriller"), rows(film.copy(status = "null", awards = "N/A", country = " ")))

    @Test fun prizesAreCounted() {
        assertEquals(172 to 269, prizes("Won 16 Primetime Emmys. 172 wins & 269 nominations total"))
        assertEquals(21 to 43, prizes("Nominated for 7 Oscars. 21 wins & 43 nominations total"))
        assertEquals(1 to 0, prizes("1 win."))
        assertEquals(0 to 1, prizes("Nominated for 1 Oscar."))
        assertEquals(1204 to 1, prizes("1,204 wins & 1 nomination"))
        listOf("", "N/A", "null").forEach { assertEquals(0 to 0, prizes(it)) }
    }

    @Test fun highlightsLeaveOutWhatIsNotKnown() {
        assertEquals(emptyList<Any>(), highlights(film.copy(status = "Released", certification = "N/A"), TitleFacts(), isShow = false))
        assertEquals(
            listOf(listOf("TV-MA", "Ongoing"), listOf("4 wins", "1 nomination")),
            highlights(film.copy(type = "series", awards = "4 wins & 1 nomination", status = "Continuing"), TitleFacts(age = "TV-MA"), isShow = true),
        )
        assertEquals("the add-on comes first", listOf(listOf("UA 16+")), highlights(film.copy(certification = "UA 16+"), TitleFacts(age = "R"), isShow = false))
    }

    @Test fun theAddonComesFirstAndTmdbFillsTheRest() {
        val meta = FullMeta(film, emptyList(), emptyList(), director = listOf("Mara Lind"))
        val facts = TitleFacts(originalTitle = "Glass Reef", language = "German", directors = listOf("Somebody Else"), writers = listOf("Noor Amin"), budget = 18_000_000)
        val found = rows(film.copy(language = "Hindi"), meta, facts)
        assertEquals("Mara Lind", found["Director"])
        assertEquals("Hindi", found["Original Language"])
        assertEquals("Noor Amin", found["Writer"])
        assertEquals("$18,000,000", found["Budget"])
        assertEquals("the same name is not said twice", null, found["Original title"])
        assertEquals("nothing earned is not a fact", null, found["Box office"])
    }
}
