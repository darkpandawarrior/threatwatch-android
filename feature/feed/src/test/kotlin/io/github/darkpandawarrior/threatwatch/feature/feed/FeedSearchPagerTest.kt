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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals

/**
 * The same staleness rule with a real [Pager], which is how the app pages: the flow answers at once and the slow part
 * is the load inside it, so cancelling has to reach the [PagingSource]. Both `flatMapLatest` and `cachedIn` drop the
 * older generation here; the test with the slow fake is the one that pins the operator.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FeedSearchPagerTest {
    @get:Rule val main = MainDispatcherRule()

    private val gate = CompletableDeferred<Unit>()
    private val total = MutableStateFlow<Int?>(null)
    private val asked = mutableListOf<String>()
    private val cancelled = mutableListOf<String>()

    /** "a" matches 99 stories and waits for [gate]; anything else matches one and answers at once. */
    private inner class Source(private val text: String) : PagingSource<Int, StoryCard>() {
        override suspend fun load(params: LoadParams<Int>): LoadResult<Int, StoryCard> {
            asked += text
            try {
                if (text == "a") gate.await()
            } catch (e: CancellationException) {
                cancelled += text
                throw e
            }
            total.value = if (text == "a") 99 else 1
            return LoadResult.Page(listOf(card("story-for-$text")), prevKey = null, nextKey = null)
        }

        override fun getRefreshKey(state: PagingState<Int, StoryCard>): Int? = null
    }

    private val repository =
        object : NewsRepository by FakeNewsRepository() {
            override val feedTotal: StateFlow<Int?> = total

            override fun feed(
                query: FeedQuery,
                onTotal: ((Int) -> Unit)?,
            ): Flow<PagingData<StoryCard>> = Pager(PagingConfig(pageSize = 20)) { Source(query.text) }.flow
        }

    @Test
    fun `an older query still loading in its pager never shows once a newer one has answered`() = runTest {
        val vm = FeedViewModel(repository, FakeFeedCacheStatus(), SavedStateHandle(), FakeLiveCheck(), FakeInsightRepository())
        val screen = PagingCollector(backgroundScope, main.testDispatcher)
        screen.collect(vm.feed)
        vm.total.launchIn(backgroundScope)
        runCurrent()

        vm.onQueryChange("a")
        advanceTimeBy(310)
        runCurrent()
        assertEquals("a", asked.last(), "the older query is loading")

        vm.onQueryChange("ab")
        advanceTimeBy(310)
        runCurrent()
        assertEquals(listOf("story-for-ab"), screen.keys)
        assertEquals(listOf("a"), cancelled, "the older load is cancelled, not left to finish")

        gate.complete(Unit)
        advanceTimeBy(5_000)
        runCurrent()

        assertEquals(listOf("story-for-ab"), screen.keys, "the older answer is not shown")
        assertEquals(1, vm.total.value, "nor is its count")
    }
}
