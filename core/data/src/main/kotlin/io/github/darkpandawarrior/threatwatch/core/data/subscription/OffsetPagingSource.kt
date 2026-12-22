package io.github.darkpandawarrior.threatwatch.core.data.subscription

import androidx.paging.PagingSource
import androidx.paging.PagingState
import io.github.darkpandawarrior.threatwatch.core.model.DataException
import io.github.darkpandawarrior.threatwatch.core.model.Outcome

internal data class OffsetPage<T>(
    val items: List<T>,
    val hasNext: Boolean,
    /** The server's total for the whole list. */
    val count: Int? = null,
)

/** The API caps `limit` at 50. */
internal const val MAX_PAGE_LIMIT = 50

/**
 * Paging 3 over the API's `limit` / `offset`. The key is the offset of the page. There is no backward
 * paging: a refresh restarts at 0, which is also what an invalidation after create or delete wants.
 * [key] is the list key: an item that shifted onto a later page is dropped, because a repeated key crashes the list.
 * [onCount] receives the server's total with every page that carries one.
 */
internal class OffsetPagingSource<T : Any>(
    private val key: (T) -> String,
    private val onCount: ((Int) -> Unit)? = null,
    private val fetch: suspend (limit: Int, offset: Int) -> Outcome<OffsetPage<T>>,
) : PagingSource<Int, T>() {
    private val seen = mutableSetOf<String>()

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, T> {
        val offset = params.key ?: 0
        val limit = params.loadSize.coerceIn(1, MAX_PAGE_LIMIT)
        return when (val outcome = fetch(limit, offset)) {
            is Outcome.Failure -> LoadResult.Error(DataException(outcome.error))
            is Outcome.Success -> {
                val page = outcome.value
                page.count?.let { onCount?.invoke(it) }
                LoadResult.Page(
                    data = page.items.filter { seen.add(key(it)) },
                    prevKey = null,
                    nextKey = (offset + page.items.size).takeIf { page.hasNext && page.items.isNotEmpty() },
                )
            }
        }
    }

    override fun getRefreshKey(state: PagingState<Int, T>): Int? = null
}
