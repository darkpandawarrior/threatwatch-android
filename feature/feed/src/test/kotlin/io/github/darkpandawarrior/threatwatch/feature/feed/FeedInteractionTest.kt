@file:OptIn(androidx.compose.runtime.InternalComposeTracingApi::class)

package io.github.darkpandawarrior.threatwatch.feature.feed

import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.remember
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import io.github.darkpandawarrior.threatwatch.core.designsystem.testing.TestTheme
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.FilterOption
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.testing.FakeFeedCacheStatus
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.card
import io.github.darkpandawarrior.threatwatch.core.uitest.sketchCount
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.TimeZone
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The screen driven by the real ViewModel over a scripted repository. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class FeedInteractionTest {
    @get:Rule val rule = createComposeRule()

    private val zone = TimeZone.getDefault()

    @Before
    fun fixZone() = TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.UTC))

    @After
    fun restoreZone() = TimeZone.setDefault(zone)

    private val now = Instant.parse("2026-12-22T12:00:00Z")

    /** [perDay] stories for each day, newest first: today is "0.x", yesterday "1.x". */
    private fun days(
        count: Int,
        perDay: Int,
    ): List<StoryCard> =
        List(count * perDay) {
            card("${it / perDay}.${it % perDay}").copy(publishedAt = now.minusSeconds(86_400L * (it / perDay) + 60L * (it % perDay)))
        }

    private val repo = FakeNewsRepository()

    /** The shared fake, but with the load states a real pager reports: the screen waits for them. */
    private val news =
        object : NewsRepository by repo {
            private val total = MutableStateFlow<Int?>(null)
            override val feedTotal: StateFlow<Int?> = total

            override fun feed(
                query: FeedQuery,
                onTotal: ((Int) -> Unit)?,
            ): Flow<PagingData<StoryCard>> =
                flow {
                    repo.feedCalls += query
                    val stories = repo.feedStories(query)
                    total.value = stories.size
                    val done = LoadState.NotLoading(endOfPaginationReached = true)
                    emit(PagingData.from(stories, LoadStates(done, done, done)))
                }
        }

    private fun start(saved: SavedStateHandle = SavedStateHandle()): FeedViewModel {
        val viewModel = FeedViewModel(news, FakeFeedCacheStatus(), saved)
        rule.setContent { TestTheme { FeedDestination(onOpenStory = {}, viewModel = viewModel) } }
        rule.waitForIdle()
        return viewModel
    }

    private fun heading(text: String) = rule.onNode(hasText(text) and isHeading())

    private fun shown(text: String): Boolean = rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun stateOf(text: String): String =
        heading(text).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.StateDescription]

    private val list: SemanticsMatcher = hasScrollToIndexAction()

    /** A paged screen with no ViewModel, so a test can decide the page size. Each composition starts a new pager. */
    @Composable
    private fun PagedScreen(stories: List<StoryCard>) {
        val pages =
            remember {
                Pager(PagingConfig(pageSize = 20, initialLoadSize = 20, prefetchDistance = 5, enablePlaceholders = false)) { ListSource(stories) }
                    .flow
                    .map { it.groupedByDay(ZoneOffset.UTC) }
            }
        FeedScreen(
            items = pages.collectAsLazyPagingItems(),
            initialQuery = "",
            total = stories.size,
            offlineSince = null,
            sections = SectionsState.Loading,
            selectedSection = null,
            onQueryChange = {},
            onSectionSelected = {},
            onRetrySections = {},
            onOpenStory = {},
            now = { now },
        )
    }

    @Test
    fun tappingADayHeadingFoldsThatDayAndSaysSo() {
        repo.feedStories = { days(count = 2, perDay = 2) }
        start()
        assertEquals("Expanded", stateOf("Today"))
        rule.onNodeWithText("Title 0.0").assertIsDisplayed()

        heading("Today").assertHeightIsAtLeast(48.dp).performClick()
        rule.waitForIdle()
        assertEquals("Collapsed", stateOf("Today"))
        assertTrue(!shown("Title 0.0"), "today's stories are folded away")
        rule.onNodeWithText("Title 1.0").assertIsDisplayed()

        heading("Today").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Title 0.0").assertIsDisplayed()
    }

    @Test
    fun foldingEveryLoadedStoryStillLoadsTheNextPage() {
        val stories = days(count = 1, perDay = 30) + days(count = 2, perDay = 3).drop(3)
        var collapsed = androidx.compose.runtime.mutableStateOf(emptySet<java.time.LocalDate>())
        rule.setContent {
            TestTheme {
                val pages =
                    remember {
                        Pager(PagingConfig(pageSize = 20, initialLoadSize = 20, prefetchDistance = 5, enablePlaceholders = false)) { ListSource(stories) }
                            .flow
                            .map { it.groupedByDay(ZoneOffset.UTC) }
                    }
                val shownPages = remember(collapsed.value) { pages.map { it.without(collapsed.value) } }
                FeedScreen(
                    items = shownPages.collectAsLazyPagingItems(),
                    initialQuery = "",
                    total = stories.size,
                    offlineSince = null,
                    sections = SectionsState.Loading,
                    selectedSection = null,
                    onQueryChange = {},
                    onSectionSelected = {},
                    onRetrySections = {},
                    onOpenStory = {},
                    collapsedDays = collapsed.value,
                    now = { now },
                )
            }
        }
        rule.waitForIdle()
        collapsed.value = setOf(java.time.LocalDate.of(2026, 12, 22))
        rule.waitUntil(5_000) { shown("Title 1.0") }
    }

    @Test
    fun theDayIndexJumpsToALoadedDay() {
        repo.feedStories = { days(count = 3, perDay = 8) }
        start()
        assertTrue(!shown("Title 2.0"), "the third day starts far down the list")

        // The index chip, not a heading: it names the date and says what a tap does.
        rule.onNode(hasText("Dec 20, 2026") and !isHeading()).performScrollTo().performClick()
        rule.waitForIdle()

        heading("Dec 20, 2026").assertIsDisplayed()
        rule.onNodeWithText("Title 2.0").assertIsDisplayed()
    }

    @Test
    fun oneDayNeedsNoIndex() {
        repo.feedStories = { days(count = 1, perDay = 3) }
        start()
        assertEquals(1, rule.onAllNodes(hasText("Today")).fetchSemanticsNodes().size, "the heading only")
    }

    @Test
    fun aFilterAppliesFromTheSheetShowsAsAChipAndCanBeRemoved() {
        repo.feedStories = { days(count = 1, perDay = 3) }
        val vm = start()

        rule.onNodeWithContentDescription("Filters").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Ransomware only").performClick()
        rule.waitForIdle()
        assertEquals(FeedFilters(ransomware = true), repo.feedCalls.last().filters)

        rule.onNodeWithText("Show 3 stories").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Filters, 1 active").assertIsDisplayed()
        rule.onNodeWithContentDescription("Remove filter Ransomware only").performClick()
        rule.waitForIdle()
        assertEquals(FeedFilters(), vm.filters.value)
    }

    @Test
    fun aNamePickedByTypingBecomesAFilter() {
        repo.feedStories = { days(count = 1, perDay = 3) }
        repo.filterResult = { _, text -> Outcome.Success(listOf("Akira", "Qilin").filter { it.startsWith(text, true) }.map { FilterOption(it, it) }) }
        val vm = start()

        rule.onNodeWithContentDescription("Filters").performClick()
        rule.onNodeWithText("Actors, products and targets").performScrollTo().performClick()
        rule.onNodeWithText("Actors").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Search: Actors").performTextInput("Qi")
        // The debounce waits on the main looper, which Robolectric only moves when told to.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
        rule.waitUntil(5_000) { (FilterField.Actors to "Qi") in repo.filterCompleted && !shown("Akira") }
        rule.onNode(hasText("Qilin") and !hasText("Search: Actors") and androidx.compose.ui.test.isToggleable()).performClick()
        rule.waitForIdle()

        assertEquals(listOf("Qilin"), vm.filters.value.entities[FilterField.Actors])
    }

    @Test
    fun noMatchForTheFiltersOffersToClearThem() {
        repo.feedStories = { if (it.filters.isEmpty) days(count = 1, perDay = 3) else emptyList() }
        val vm = start(SavedStateHandle(mapOf("filters" to FeedFilters(ransomware = true))))

        rule.onNodeWithText("No stories match these filters").assertIsDisplayed()
        rule.onNodeWithText("Clear filters").performClick()
        rule.waitForIdle()

        assertEquals(FeedFilters(), vm.filters.value)
        rule.onNodeWithText("Title 0.0").assertIsDisplayed()
    }

    @Test
    fun clearAllDropsEveryChip() {
        repo.feedStories = { days(count = 1, perDay = 3) }
        val vm = start(SavedStateHandle(mapOf("filters" to FeedFilters(ransomware = true))))
        rule.onNode(hasText("Clear all")).performClick()
        rule.waitForIdle()
        assertEquals(FeedFilters(), vm.filters.value)
        assertTrue(rule.onAllNodes(hasContentDescription("Remove filter Ransomware only")).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun aRefreshThatBringsNewStoriesKeepsTheStoryBeingRead() {
        val older = days(count = 1, perDay = 15)
        var served = older
        lateinit var source: ListSource<StoryCard>
        rule.setContent {
            TestTheme {
                val pages =
                    remember {
                        Pager(PagingConfig(pageSize = 20, initialLoadSize = 20, enablePlaceholders = false)) { ListSource(served).also { source = it } }
                            .flow
                            .map { it.groupedByDay(ZoneOffset.UTC) }
                    }
                FeedScreen(
                    items = pages.collectAsLazyPagingItems(),
                    initialQuery = "",
                    total = served.size,
                    offlineSince = null,
                    sections = SectionsState.Loading,
                    selectedSection = null,
                    onQueryChange = {},
                    onSectionSelected = {},
                    onRetrySections = {},
                    onOpenStory = {},
                    now = { now },
                )
            }
        }
        rule.onNode(list).performScrollToIndex(6)
        rule.waitForIdle()
        val reading = rule.onNodeWithText("Title 0.5").fetchSemanticsNode().positionInRoot

        served = List(3) { card("new.$it").copy(publishedAt = now.plusSeconds(60L - it)) } + older
        rule.runOnIdle { source.invalidate() }
        rule.waitForIdle()

        assertEquals(reading, rule.onNodeWithText("Title 0.5").fetchSemanticsNode().positionInRoot)
    }

    @Test
    fun pickedDatesComeBackUnchangedFromTheDatePicker() {
        repo.feedStories = { days(count = 1, perDay = 3) }
        val picked = dayRange(Instant.parse("2026-12-19T00:00:00Z").toEpochMilli(), Instant.parse("2026-12-20T00:00:00Z").toEpochMilli(), ZoneOffset.UTC)
        val vm = start(SavedStateHandle(mapOf("filters" to FeedFilters(published = picked))))

        rule.onNodeWithContentDescription("Filters, 1 active").performClick()
        rule.waitForIdle()
        // The chip over the list and the one in the sheet carry the same words; the sheet's is the selectable one.
        rule.onNode(hasText("Dec 19, 2026 to Dec 20, 2026") and androidx.compose.ui.test.isSelectable()).performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Use dates").performClick()
        rule.waitForIdle()

        assertEquals(picked, vm.filters.value.published)
    }

    @Test
    fun theScrollPositionSurvivesProcessDeathEvenPastTheFirstPage() {
        val stories = days(count = 4, perDay = 25)
        val restoration = StateRestorationTester(rule)
        restoration.setContent { TestTheme { PagedScreen(stories) } }
        rule.waitForIdle()
        // Page down until row 60 exists, as a user would.
        listOf(18, 38, 58, 60).forEach {
            rule.onNode(list).performScrollToIndex(it)
            rule.waitForIdle()
        }
        val top = "Title 2.7" // row 60: three headings and 57 stories sit above it
        rule.onNodeWithText(top).assertIsDisplayed()

        restoration.emulateSavedInstanceStateRestore()

        rule.waitUntil(5_000) { shown(top) }
        rule.onNodeWithText(top).assertIsDisplayed()
    }

    @Test
    fun theHeroLeavesOnceItHasCollapsedAndComesBackAtTheTop() {
        repo.feedStories = { days(count = 1, perDay = 20) }
        start()
        assertEquals(1, rule.sketchCount("sketch:full"))

        rule.onNode(list).performTouchInput { swipeUp() }
        rule.waitForIdle()
        assertEquals(0, rule.sketchCount("sketch:full"), "a collapsed hero must not keep drawing")

        rule.onNode(list).performScrollToIndex(0)
        rule.onNode(list).performTouchInput { swipeDown() }
        rule.waitForIdle()
        assertEquals(1, rule.sketchCount("sketch:full"))
    }

    @Test
    fun aShortScrollRecomposesNeitherTheHeroNorTheCardsAlreadyThere() {
        repo.feedStories = { days(count = 1, perDay = 20) }
        start()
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
            rule.onNode(list).performTouchInput {
                down(center)
                repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(0f, -8f)) }
                up()
            }
            rule.waitForIdle()
        } finally {
            Composer.setTracer(null)
        }

        assertEquals(0, ran.count { it == "FeedHero" }, "the collapsing masthead moves in layout only")
        assertEquals(0, ran.count { it == "FeedScreen" })
        // At most the one card the scroll brought into view.
        assertTrue(ran.count { it == "StoryCard" } <= 1, "cards recomposed: ${ran.count { it == "StoryCard" }}")
    }
}
