package io.github.darkpandawarrior.threatwatch.core.data

import androidx.paging.PagingConfig
import androidx.paging.PagingSource
import androidx.paging.PagingState
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class KeepPlacePagingSourceTest {
    private val saved =
        object : PagingSource<Int, String>() {
            override suspend fun load(params: LoadParams<Int>): LoadResult<Int, String> = LoadResult.Page(emptyList(), null, null)

            override fun getRefreshKey(state: PagingState<Int, String>): Int? = null
        }

    private fun key(
        rowsAbove: Int,
        anchor: Int?,
    ): Int? {
        val page = PagingSource.LoadResult.Page(List(20) { "$it" }, rowsAbove, rowsAbove + 20, itemsBefore = rowsAbove, itemsAfter = 0)
        val state = PagingState(listOf(page), anchor, PagingConfig(pageSize = 20, initialLoadSize = 60, enablePlaceholders = false), 0)
        return KeepPlacePagingSource(saved).getRefreshKey(state)
    }

    @Test
    fun `the place is counted from the top of the saved list, not from the first row held`() {
        assertEquals(82, key(rowsAbove = 100, anchor = 12))
        assertEquals(0, key(rowsAbove = 0, anchor = 12))
        assertNull(key(rowsAbove = 100, anchor = null))
    }
}
