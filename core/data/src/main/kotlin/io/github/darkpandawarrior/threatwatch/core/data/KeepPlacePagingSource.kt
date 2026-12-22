package io.github.darkpandawarrior.threatwatch.core.data

import androidx.paging.PagingSource
import androidx.paging.PagingState

/**
 * Room's source for the saved feed, with its refresh key put right. Without placeholders Paging counts the
 * reader's place from the first row it holds, and Room takes it as counted from the top of the table, so every
 * page appended (which rewrites the table) moved the list back and the row being read left the screen. The first
 * held page knows how many rows are above it.
 */
internal class KeepPlacePagingSource<T : Any>(
    private val saved: PagingSource<Int, T>,
) : PagingSource<Int, T>() {
    init {
        saved.registerInvalidatedCallback(::invalidate)
        registerInvalidatedCallback(saved::invalidate)
    }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, T> = saved.load(params)

    override fun getRefreshKey(state: PagingState<Int, T>): Int? {
        val anchor = state.anchorPosition ?: return null
        val above = state.pages.firstOrNull()?.itemsBefore?.takeIf { it != LoadResult.Page.COUNT_UNDEFINED } ?: 0
        return maxOf(0, above + anchor - state.config.initialLoadSize / 2)
    }
}
