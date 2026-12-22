package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.paging.ExperimentalPagingApi
import androidx.paging.LoadType
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingState
import androidx.paging.RemoteMediator
import io.github.darkpandawarrior.threatwatch.core.model.PublishedRange
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.testing.MainDispatcherRule
import io.github.darkpandawarrior.threatwatch.core.testing.card
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class FeedRowsTest {
    @get:Rule val main = MainDispatcherRule()

    /** The server cannot be reached: the refresh fails and nothing else is ever asked of it. */
    @OptIn(ExperimentalPagingApi::class)
    private class Unreachable : RemoteMediator<Int, StoryCard>() {
        override suspend fun load(
            loadType: LoadType,
            state: PagingState<Int, StoryCard>,
        ): MediatorResult = MediatorResult.Error(IOException("down"))
    }

    @OptIn(ExperimentalPagingApi::class)
    @Test
    fun `a saved copy is headed even though the server has not been asked for anything earlier`() = runTest {
        // Offline: the database source has everything from the top, the mediator never gets as far as prepend.
        val pages =
            Pager(PagingConfig(pageSize = 4, enablePlaceholders = false), remoteMediator = Unreachable()) { ListSource(listOf(card("a"))) }
                .flow
                .map { it.groupedByDay(ZoneOffset.UTC) }
        val screen = PagingCollector(backgroundScope, main.testDispatcher)
        screen.collect(pages)
        runCurrent()

        assertEquals(listOf("day:2026-12-20", "a"), screen.rows.map { it.key })
    }

    @Test
    fun `a day that runs over a page boundary is headed once`() = runTest {
        val stories = List(9) { card("k$it").copy(publishedAt = Instant.parse("2026-12-20T10:00:00Z").minusSeconds(it * 3_600L * 4)) }
        val pages =
            Pager(PagingConfig(pageSize = 4, initialLoadSize = 4, prefetchDistance = 20, enablePlaceholders = false)) { ListSource(stories) }
                .flow
                .map { it.groupedByDay(ZoneOffset.UTC) }
        val screen = PagingCollector(backgroundScope, main.testDispatcher)
        screen.collect(pages)
        runCurrent()
        screen.readToEnd()
        runCurrent()

        assertEquals(stories.map { it.activityKey }, screen.keys)
        val headings = screen.rows.filterIsInstance<FeedRow.Day>()
        assertEquals(listOf(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 19)), headings.map { it.day })
    }

    @Test
    fun `picked dates are whole days in the user's zone, both ends included`() {
        val zone = ZoneId.of("Asia/Kolkata")
        fun utcMidnight(day: String) = Instant.parse("${day}T00:00:00Z").toEpochMilli()

        assertEquals(
            PublishedRange.Between(Instant.parse("2026-12-18T18:30:00Z"), Instant.parse("2026-12-20T18:29:59Z")),
            dayRange(utcMidnight("2026-12-19"), utcMidnight("2026-12-20"), zone),
        )
        assertEquals(
            PublishedRange.Between(Instant.parse("2026-12-18T18:30:00Z"), Instant.parse("2026-12-19T18:29:59Z")),
            dayRange(utcMidnight("2026-12-19"), null, zone),
            "one picked day means that day",
        )
    }
}
