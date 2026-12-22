package io.github.darkpandawarrior.threatwatch.core.data.subscription

import androidx.paging.PagingSource.LoadParams
import androidx.paging.PagingSource.LoadResult
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class OffsetPagingSourceTest {
    @Test
    fun `an item that shifts onto the next page is dropped and paging goes on from the server's offset`() = runTest {
        var rows = listOf("a", "b", "c", "d")
        val source =
            OffsetPagingSource(key = { row: String -> row }) { limit, offset ->
                Outcome.Success(OffsetPage(rows.drop(offset).take(limit), hasNext = offset + limit < rows.size))
            }

        val first = source.load(LoadParams.Refresh(null, 2, false)) as LoadResult.Page
        rows = listOf("new") + rows
        val second = source.load(LoadParams.Append(2, 2, false)) as LoadResult.Page

        assertEquals(listOf("a", "b"), first.data)
        assertEquals(listOf("c"), second.data)
        assertEquals(4, second.nextKey)
    }
}
