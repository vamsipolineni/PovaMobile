package com.pova.ui.data

import com.pova.ui.screens.findTitles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which titles the filters of Discover show, and what a search finds. */
class DiscoverSortingTest {
    private fun title(id: String, type: String, name: String, year: String = "2024", vararg genres: String) =
        CatalogItem(id, type, name, null, null, description = "", year = year, rating = "", genres = genres.toList(), addonName = "A", addonBaseUrl = "a")

    private val dune = title("tt1", "movie", "Dune", "2021", "Sci-Fi")
    private val lanterns = title("tt2", "series", "Lanterns", "2024", "Drama")
    private val anime = title("k3", "anime", "Quiet Blades", "2023", "Animation", "Reality")
    private val late = title("tt4", "series", "Late Hour", "2020", "Comedy", "Talk-Show")
    private val island = title("tt5", "series", "Island Life", "2020", "Reality-TV")
    private val channel = title("c6", "tv", "Nova News", "", "News")
    private val murders = title("x7", "movie", "Only Murders in London Season 6", "2026", "Comedy")
    private val coded = title("x8", "movie", "Harbour S05", "2022", "Crime")
    private val wrong = title("x9", "movie", "Night Ferry", "2024", "Drama")
    private val other = title("x10", "other", "Village Song", "2022", "Drama")
    private val openSeason = title("tt11", "movie", "Open Season 2", "2008", "Animation")
    private val sameName = title("tt12", "movie", "Lanterns", "2024", "Horror")
    private val podcast = title("p13", "podcast", "Film Talk", "2024")
    private val ferry = title("tt14", "series", "Night Ferry", "2024", "Drama")
    private val all = listOf(ferry, dune, lanterns, anime, late, island, channel, murders, coded, wrong, other, openSeason, sameName, podcast)
    private val rows = listOf(CatalogRow("r", "Row", all))
    private fun shown(filter: String, genre: String = "All Genres", sort: String = "Default") = findTitles("", rows, emptyList(), filter, genre, sort).titles.map { it.id }.toSet()

    @Test fun everyFilterShowsOnlyItsOwn() {
        assertEquals("\"other\" is not a film", setOf("tt1", "tt11", "tt12"), shown("Movies"))
        assertEquals(setOf("tt2", "tt14", "k3", "x7", "x8", "x9"), shown("Series"))
        assertEquals(setOf("tt4", "tt5"), shown("TV Shows"))
        assertEquals(all.map { it.id }.toSet(), shown("All"))
    }

    @Test fun filtersWorkTogether() {
        assertEquals(setOf("tt4"), shown("TV Shows", "Comedy"))
        assertEquals(setOf("x7"), shown("Series", "comedy"))
        assertEquals(setOf("tt1", "tt11"), shown("Movies") - "tt12")
        assertEquals(listOf("tt12", "tt1", "tt11"), findTitles("", rows, emptyList(), "Movies", "All Genres", "Newest").titles.map { it.id })
    }

    /** Seen on a phone: One Piece and Panchayat among the films, because their add-on calls everything "other". */
    @Test fun titlesCalledOtherGoWhereTheyBelong() {
        fun found(filter: String, known: (CatalogItem) -> Boolean?) = findTitles("", rows, emptyList(), filter, "All Genres", "Default", known)
        assertEquals("asked about", listOf("x10"), found("Movies") { null }.unsure.map { it.id })
        fun ids(filter: String, show: Boolean) = found(filter) { if (it.id == "x10") show else null }.titles.map { it.id }
        assertTrue("x10" in ids("Movies", false) && "x10" !in ids("Series", false))
        assertTrue("x10" in ids("Series", true) && "x10" !in ids("Movies", true))
    }

    private fun search(q: String, remote: List<CatalogItem>, local: List<CatalogItem> = emptyList(), filter: String = "All") =
        findTitles(q, listOf(CatalogRow("r", "Row", local)), remote, filter, "All Genres", "Default").titles.map { it.title }

    @Test fun aSearchDoesNotNeedTheExactName() {
        val london = title("tt20", "series", "Only Murders in London", "2026")
        val building = title("tt21", "series", "Only Murders in the Building", "2021")
        assertEquals(listOf("Only Murders in London", "Only Murders in the Building", "La Casa"), search("only murders in the london", listOf(title("tt22", "series", "La Casa"), building, london)))
        assertEquals("also from Home alone", listOf("Only Murders in London", "Only Murders in the Building"), search("only murders in the london", emptyList(), listOf(building, dune, london)))
        val spider = listOf(title("tt23", "movie", "Spider-Man: No Way Home"))
        for (typed in listOf("spiderman", "spider man no way", "Spider-Man No Way Home", "no way home")) assertEquals(typed, listOf("Spider-Man: No Way Home"), search(typed, emptyList(), spider))
        assertEquals(listOf("Amélie"), search("amelie", emptyList(), listOf(title("tt24", "movie", "Amélie"))))
        assertEquals(listOf("పుష్ప"), search("పుష్ప", emptyList(), listOf(title("tt25", "movie", "పుష్ప"), title("tt26", "movie", "బాహుబలి"))))
        assertEquals("the closest first", listOf("Dune", "Dune Part Two", "The Dune Story"), search("dune", listOf(title("a", "movie", "The Dune Story"), title("b", "movie", "Dune Part Two"), dune)))
        assertEquals("with a filter", emptyList<String>(), search("dune", listOf(dune), filter = "Series"))
    }

    @Test fun fewerWordsAreAskedStepByStep() {
        assertEquals(listOf("only murders london", "only murders", "only"), SearchMatch.shorter("Only Murders in the London").filter { it != "only murders in the london" })
        assertEquals(emptyList<String>(), SearchMatch.shorter("Dune"))
    }

    @Test fun aListThatIgnoresTheSearchIsNoAnswer() {
        assertFalse(SearchMatch.isAnswer("harbour", listOf(dune, late, island, lanterns)))
        assertTrue(SearchMatch.isAnswer("harbour", listOf(dune, late, island, lanterns, coded)))
        assertTrue("another language", SearchMatch.isAnswer("money heist", listOf(title("t", "series", "La Casa de Papel"))))
    }

    /** Seen on a phone: "black clover" with Sort on Newest showed other anime of this year, and what was looked for far below. */
    @Test fun whatWasLookedForStaysFirstInEveryOrder() {
        val clover = title("tt30", "series", "Black Clover", "2017")
        val sword = title("tt31", "movie", "Black Clover: Sword of the Wizard King", "2023")
        val usual = listOf(title("u1", "series", "Witch Hat Atelier", "2026"), title("u2", "series", "Gachiakuta", "2025"), title("u3", "movie", "Look Back", "2024"), title("u4", "series", "Solo Leveling", "2024"))
        fun order(sort: String) = findTitles("black clover", emptyList(), usual + clover + sword, "All", "All Genres", sort).titles.map { it.title }.take(2)
        assertEquals("newest", listOf(sword.title, clover.title), order("Newest"))
        assertEquals("default", listOf(clover.title, sword.title), order("Default"))
        assertEquals(setOf(clover.title, sword.title), order("Top Rated").toSet())
    }

    @Test fun onlyTheFittingTitleIsTakenFromAUsualList() {
        val clover = title("tt30", "series", "Black Clover", "2017")
        val usual = (1..20).map { title("u$it", "series", "Usual $it", "2026") }
        assertEquals(listOf(clover), SearchMatch.answers("black clover", usual + clover))
        assertEquals(emptyList<CatalogItem>(), SearchMatch.answers("black clover", usual))
        val real = listOf(clover, title("a", "movie", "Black Clover: Sword of the Wizard King"), title("b", "series", "Squishy! Black Clover"), title("c", "series", "Burakku Kuroba"))
        assertEquals("another name of the same show stays", real, SearchMatch.answers("black clover", real))
        assertEquals("nothing by that name, but few", usual.take(2), SearchMatch.answers("money heist", usual.take(2)))
    }
}
