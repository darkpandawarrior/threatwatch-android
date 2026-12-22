@file:OptIn(androidx.compose.runtime.InternalComposeTracingApi::class)

package io.github.darkpandawarrior.threatwatch.feature.feed

import android.os.Looper
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.paging.compose.collectAsLazyPagingItems
import io.github.darkpandawarrior.threatwatch.core.designsystem.testing.TestTheme
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.LiveState
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.DataException
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FeedFiltersCodec
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Section
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.testing.FakeFeedCacheStatus
import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeLiveCheck
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.card
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the live check puts on the feed: the time since the last answer, and new stories. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class FeedLiveTest {
    @get:Rule val rule = createComposeRule()

    private val start = Instant.parse("2026-12-22T12:00:00Z")
    private var now = start
    private var live by mutableStateOf(LiveState(lastSuccessAt = start.minusSeconds(12)))
    private var newCount by mutableIntStateOf(0)
    private var shown = 0

    private val today = LocalDate.of(2026, 12, 22)

    private fun rows(
        keys: List<String>,
        day: LocalDate = today,
    ): List<FeedRow> = listOf(FeedRow.Day(day)) + keys.map { FeedRow.Story(card(it), day) }

    private val stories = rows(List(30) { "s$it" })

    private fun loaded(
        rows: List<FeedRow>,
        refresh: LoadState = LoadState.NotLoading(endOfPaginationReached = false),
    ): PagingData<FeedRow> {
        val rest = LoadState.NotLoading(endOfPaginationReached = true)
        return PagingData.from(rows, LoadStates(refresh, rest, rest))
    }

    private val pages = MutableStateFlow(loaded(stories))

    /** Every read of the sections' list: the screen reads it each time it is composed. */
    private class CountingList<T>(private val all: List<T>) : AbstractList<T>() {
        var reads = 0
        override val size: Int get() = all.size

        override fun get(index: Int): T = all[index].also { reads++ }
    }

    private val sectionList = CountingList(listOf(Section("ransomware_activity", "Ransomware Activity")))
    private var sections by mutableStateOf<SectionsState>(SectionsState.Loaded(sectionList))
    private var retries = 0

    private fun show() {
        rule.setContent {
            TestTheme {
                FeedScreen(
                    items = pages.collectAsLazyPagingItems(),
                    initialQuery = "",
                    total = 80,
                    offlineSince = null,
                    sections = sections,
                    selectedSection = null,
                    onQueryChange = {},
                    onSectionSelected = {},
                    onRetrySections = { retries++ },
                    onOpenStory = {},
                    now = { now },
                    live = live,
                    newCount = newCount,
                    onShowNew = {
                        shown++
                        newCount = 0
                    },
                )
            }
        }
        rule.waitForIdle()
    }

    private fun seconds(n: Long) {
        now = now.plusSeconds(n)
        rule.mainClock.advanceTimeBy(1_100)
        rule.waitForIdle()
    }

    private fun there(text: String) = rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private val list = hasScrollToIndexAction()

    @Test
    fun `the status says how long ago the last check was and stops saying LIVE after two intervals`() {
        show()
        rule.onNodeWithText("LIVE").assertIsDisplayed()
        rule.onNodeWithText("Checked 12 s ago").assertIsDisplayed()

        seconds(30)
        rule.onNodeWithText("Checked 42 s ago").assertIsDisplayed()

        seconds(90)
        rule.onNodeWithText("Checked 2 min ago").assertIsDisplayed()
        rule.onNodeWithText("NOT UPDATED").assertIsDisplayed()

        live = LiveState(lastSuccessAt = now)
        rule.waitForIdle()
        rule.onNodeWithText("LIVE").assertIsDisplayed()
        rule.onNodeWithText("Checked just now").assertIsDisplayed()
    }

    @Test
    fun `before anything has answered it says loading and no time`() {
        live = LiveState()
        show()
        rule.onNodeWithText("LOADING").assertIsDisplayed()
        assertEquals(0, rule.onAllNodes(hasText("Checked", substring = true)).fetchSemanticsNodes().size)
    }

    @Test
    fun `the ticking text recomposes neither the screen nor the list`() {
        show()
        val before = sectionList.reads
        val ran = mutableListOf<String>()
        Composer.setTracer(
            object : CompositionTracer {
                override fun isTraceInProgress() = true

                override fun traceEventStart(
                    key: Int,
                    dirty1: Int,
                    dirty2: Int,
                    info: String,
                ) {
                    ran += info.substringBefore(' ').substringAfterLast('.')
                }

                override fun traceEventEnd() = Unit
            },
        )
        try {
            repeat(3) { seconds(1) }
        } finally {
            Composer.setTracer(null)
        }
        rule.onNodeWithText("Checked 15 s ago").assertIsDisplayed()
        assertTrue("FeedHeader" in ran, "the header ticked: $ran")
        assertEquals(0, ran.count { it == "FeedScreen" || it == "StoryList" || it == "StoryCard" }, "$ran")
        assertEquals(before, sectionList.reads)
    }

    @Test
    fun `a failed reload that a later check makes good no longer says not updated`() {
        show()
        pages.value = loaded(stories, LoadState.Error(DataException(DataError.Network.Server(500))))
        rule.waitForIdle()
        rule.onNodeWithText("NOT UPDATED").assertIsDisplayed()
        rule.onNodeWithText("Couldn't refresh. Showing what is already loaded.").assertIsDisplayed()

        seconds(60)
        live = LiveState(lastSuccessAt = now)
        rule.waitForIdle()

        rule.onNodeWithText("LIVE").assertIsDisplayed()
        assertTrue(!there("Couldn't refresh. Showing what is already loaded."))
    }

    @Test
    fun `at the top new stories are taken at once and no chip is offered`() {
        show()
        newCount = 2
        rule.waitForIdle()
        assertEquals(1, shown)
        assertTrue(!there("2 new stories"))
    }

    @Test
    fun `further down the list stays where it is and a chip leads back up`() {
        show()
        rule.onNode(list).performScrollToIndex(12)
        rule.waitForIdle()
        newCount = 2
        rule.waitForIdle()

        assertEquals(0, shown, "nothing changes under the reader")
        rule.onNodeWithText("Title s11").assertIsDisplayed()
        rule.onNodeWithText("2 new stories").assertIsDisplayed()

        rule.onNodeWithText("2 new stories").performClick()
        rule.waitForIdle()

        rule.onNodeWithText("Title s0").assertIsDisplayed()
        assertEquals(1, shown)
        assertTrue(!there("2 new stories"))
    }

    @Test
    fun `new stories are announced politely and the ticking time never is`() {
        show()
        rule.onNode(list).performScrollToIndex(12)
        newCount = 1
        rule.waitForIdle()

        val polite = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        rule.onNode(polite and hasContentDescription("1 new story")).assertExists()
        assertEquals(
            0,
            rule.onAllNodes(hasText("Checked", substring = true) and SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
                .fetchSemanticsNodes().size,
        )
    }

    @Test
    fun `a story of a new day that arrives at the top is on screen`() {
        show()
        pages.value = loaded(rows(listOf("fresh"), today.plusDays(1)) + stories)
        rule.waitForIdle()
        rule.onNodeWithText("Title fresh").assertIsDisplayed()
    }

    @Test
    fun `sections that cannot be loaded say so and offer a retry`() {
        sections = SectionsState.Failed(DataError.Network.NoConnection)
        show()
        rule.onNodeWithText("Couldn't load sections. Try again").performClick()
        assertEquals(1, retries)
    }

    /** A feed whose section "broken" cannot be fetched. */
    private class OneBrokenSection(private val rest: FakeNewsRepository = FakeNewsRepository()) : NewsRepository by rest {
        override fun feed(
            query: FeedQuery,
            onTotal: ((Int) -> Unit)?,
        ): Flow<PagingData<StoryCard>> =
            if (query.sectionKey != "broken" && query.text != "broken" && query.filters.ransomware != true) {
                rest.feed(query, onTotal)
            } else {
                Pager(PagingConfig(pageSize = 20)) {
                    object : PagingSource<Int, StoryCard>() {
                        override suspend fun load(params: LoadParams<Int>): LoadResult<Int, StoryCard> = LoadResult.Error(DataException(DataError.Network.Server(500)))

                        override fun getRefreshKey(state: PagingState<Int, StoryCard>): Int? = null
                    }
                }.flow
            }

        override suspend fun sections() = Outcome.Success(listOf(Section("broken", "Broken"), Section("fine", "Fine")))
    }

    private fun destination(): FeedViewModel {
        val viewModel = FeedViewModel(OneBrokenSection(), FakeFeedCacheStatus(), SavedStateHandle(), FakeLiveCheck(), FakeInsightRepository())
        rule.setContent { TestTheme { FeedDestination(onOpenStory = {}, viewModel = viewModel) } }
        rule.waitForIdle()
        rule.onNodeWithText("Title |").assertIsDisplayed()
        return viewModel
    }

    @Test
    fun `a section that fails to load shows none of the stories of the list before it`() {
        val viewModel = destination()

        viewModel.onSectionSelected("broken")
        rule.waitForIdle()

        assertTrue(!there("Title |"), "the All list is still up")
        rule.onNodeWithText("NOT LOADED").assertIsDisplayed()
    }

    @Test
    fun `a search that fails to load shows none of the stories of the list before it`() {
        val viewModel = destination()

        viewModel.onQueryChange("broken")
        // The view model's debounce runs on the main looper, which the compose clock does not move.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(FeedViewModel.SEARCH_DEBOUNCE_MS + 100))
        rule.waitForIdle()

        assertTrue(!there("Title |"), "the list from before the search is still up")
        rule.onNodeWithText("NOT LOADED").assertIsDisplayed()
    }

    @Test
    fun `a filtered list whose new filters fail shows none of the old ones stories`() {
        val start = FeedFiltersCodec.encode(FeedFilters(ransomware = false))
        val viewModel =
            FeedViewModel(OneBrokenSection(), FakeFeedCacheStatus(), SavedStateHandle(mapOf("encodedFilters" to start)), FakeLiveCheck(), FakeInsightRepository())
        rule.setContent { TestTheme { FilteredFeedDestination(onBack = {}, onOpenStory = {}, onWatch = {}, viewModel = viewModel) } }
        rule.waitForIdle()
        rule.onNodeWithText("Title |").assertIsDisplayed()

        viewModel.onFiltersChange(FeedFilters(ransomware = true))
        rule.waitForIdle()

        assertTrue(!there("Title |"), "the list of the old filters is still up")
    }
}
