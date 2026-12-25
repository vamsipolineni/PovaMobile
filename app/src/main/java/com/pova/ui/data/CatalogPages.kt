package com.pova.ui.data

import androidx.paging.PagingSource
import androidx.paging.PagingState
import kotlinx.coroutines.CancellationException

/**
 * A whole catalog, page by page. The first page is the Home row that is already loaded; later
 * pages use the add-on protocol's `skip`. It ends when a page brings nothing new, which also
 * covers add-ons that ignore `skip` and send the same titles again.
 */
class CatalogPages(
    private val firstPage: List<CatalogItem>,
    private val fetch: (suspend (skip: Int) -> List<CatalogItem>)?,
) : PagingSource<Int, CatalogItem>() {
    private val seen = HashSet<String>()

    override fun getRefreshKey(state: PagingState<Int, CatalogItem>): Int? = null

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, CatalogItem> {
        val skip = params.key ?: 0
        return try {
            val page = if (skip == 0) firstPage else fetch?.invoke(skip).orEmpty()
            val fresh = page.filter { seen.add("${it.type}:${it.id}") }
            val next = if (fresh.isEmpty() || fetch == null) null else skip + page.size
            LoadResult.Page(fresh, prevKey = null, nextKey = next)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }
}
