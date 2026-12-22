package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.paging.PagingSource
import androidx.paging.PagingState

/** An offset-paged source over [all], like the network feed: it only ever grows downward. */
class ListSource<T : Any>(private val all: List<T>) : PagingSource<Int, T>() {
    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, T> {
        val offset = params.key ?: 0
        val page = all.drop(offset).take(params.loadSize)
        val next = offset + page.size
        return LoadResult.Page(page, prevKey = null, nextKey = next.takeIf { it < all.size })
    }

    override fun getRefreshKey(state: PagingState<Int, T>): Int? = null
}
