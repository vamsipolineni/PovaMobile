package com.pova.ui.data

import androidx.paging.PagingConfig
import androidx.paging.PagingSource
import androidx.paging.testing.TestPager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

fun title(id: String, name: String = "Title $id") = CatalogItem(
    id = id, type = "movie", title = name, posterUrl = null, backgroundUrl = null, description = "About $name",
    year = "2024", rating = "7.9", genres = listOf("Drama", "Mystery"), addonName = "Test", addonBaseUrl = "https://addon.test",
)

class CatalogPagesTest {
    private val all = (1..25).map { title("m$it") }
    private fun pager(fetch: (suspend (Int) -> List<CatalogItem>)?) =
        TestPager(PagingConfig(10), CatalogPages(all.take(10), fetch))

    private suspend fun TestPager<Int, CatalogItem>.everything(): List<String> {
        refresh()
        while (append() != null) Unit
        return getPages().flatMap { it.data }.map { it.id }
    }

    @Test fun readsToTheEnd() = runTest {
        val skips = mutableListOf<Int>()
        val ids = pager { skip -> skips += skip; all.drop(skip).take(10) }.everything()
        assertEquals(all.map { it.id }, ids)
        assertEquals(listOf(10, 20, 25), skips)
    }

    @Test fun anAddonThatIgnoresSkipEndsInsteadOfRepeating() = runTest {
        assertEquals(10, pager { all.take(10) }.everything().size)
    }

    @Test fun rowsWithoutACatalogHaveOnePage() = runTest {
        assertEquals(10, pager(null).everything().size)
    }

    @Test fun failuresAreReportedForRetry() = runTest {
        val pager = pager { error("HTTP 500") }
        pager.refresh()
        assertTrue(pager.append() is PagingSource.LoadResult.Error)
    }
}
