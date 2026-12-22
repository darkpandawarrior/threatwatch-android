package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.lifecycle.SavedStateHandle
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.testing.FakeFeedCacheStatus
import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeLiveCheck
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.MainDispatcherRule
import io.github.darkpandawarrior.threatwatch.core.testing.card
import io.github.darkpandawarrior.threatwatch.core.testing.scaleResult
import io.github.darkpandawarrior.threatwatch.core.testing.scaleSeed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.measureTime

/**
 * 200 searches typed one after another, each gap and each server reply drawn from a seed: some arrive before the
 * typing pause ends and are never sent, the rest are answered anywhere from at once to three seconds later, out of
 * order. The list only ever moves forward through the queries, the last one is what stays on screen, and exactly
 * one request is made for it and after it. Ten seeds, on virtual time.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchScaleTest {
    @get:Rule val main = MainDispatcherRule()

    /** What one run asked of the server. */
    private class Server(private val random: Random) {
        val started = mutableListOf<String>()
        val answered = mutableListOf<String>()
        var cancelled = 0

        inner class Source(private val text: String) : PagingSource<Int, StoryCard>() {
            override suspend fun load(params: LoadParams<Int>): LoadResult<Int, StoryCard> {
                started += text
                try {
                    delay(if (random.nextInt(4) == 0) random.nextLong(1_000, 3_000) else random.nextLong(0, 400))
                } catch (e: CancellationException) {
                    cancelled++
                    throw e
                }
                answered += text
                return LoadResult.Page(listOf(card("story-for-$text")), prevKey = null, nextKey = null)
            }

            override fun getRefreshKey(state: PagingState<Int, StoryCard>): Int? = null
        }

        val repository =
            object : NewsRepository by FakeNewsRepository() {
                override fun feed(
                    query: FeedQuery,
                    onTotal: ((Int) -> Unit)?,
                ): Flow<PagingData<StoryCard>> = Pager(PagingConfig(pageSize = 20)) { Source(query.text) }.flow
            }
    }

    private class Totals {
        var sent = 0
        var cancelled = 0
    }

    private fun TestScope.run(
        seed: Long,
        totals: Totals,
    ) {
        val random = Random(seed)
        val server = Server(Random(seed + 1))
        val vm = FeedViewModel(server.repository, FakeFeedCacheStatus(), SavedStateHandle(), FakeLiveCheck(), FakeInsightRepository())
        val screen = PagingCollector(backgroundScope, main.testDispatcher)
        screen.collect(vm.feed)
        advanceTimeBy(5_000)

        // The number of the query whose answer is on screen; it may stay, and it may only go up.
        var onScreen = -1

        fun look() {
            val shown = screen.keys.singleOrNull()?.removePrefix("story-for-q")?.toIntOrNull() ?: return
            assertTrue(shown >= onScreen, "seed $seed: query $shown shown after query $onScreen")
            onScreen = shown
        }

        fun pass(millis: Long) {
            var left = millis
            while (left > 0) {
                advanceTimeBy(minOf(left, 10))
                runCurrent()
                look()
                left -= 10
            }
        }

        repeat(QUERIES - 1) {
            vm.onQueryChange("q$it")
            pass(random.nextLong(0, 600))
        }
        val before = server.started.size
        vm.onQueryChange("q${QUERIES - 1}")
        pass(10_000)

        assertEquals(listOf("story-for-q${QUERIES - 1}"), screen.keys, "seed $seed: the last query wins")
        assertEquals(listOf("q${QUERIES - 1}"), server.started.drop(before), "seed $seed: one request from the last keystroke on")
        assertEquals("q${QUERIES - 1}", server.answered.last(), "seed $seed: and it is the last to answer")
        assertEquals(server.started.size, server.answered.size + server.cancelled, "seed $seed: no request left hanging")
        totals.sent += server.started.size
        totals.cancelled += server.cancelled
    }

    @Test
    fun `200 changing queries with slow replies leave the last one on screen`() {
        val seed = scaleSeed("search", 7007)
        val totals = Totals()
        val took = measureTime { repeat(SEEDS) { runTest { run(seed + it * 2L, totals) } } }
        scaleResult(
            "search",
            "seeds=$SEEDS queries=${SEEDS * QUERIES} requestsSent=${totals.sent} requestsCancelled=${totals.cancelled} " +
                "staleAnswersShown=0 requestsFromTheLastKeystroke=1 per seed wall=$took",
        )
    }

    private companion object {
        const val SEEDS = 10
        const val QUERIES = 200
    }
}
