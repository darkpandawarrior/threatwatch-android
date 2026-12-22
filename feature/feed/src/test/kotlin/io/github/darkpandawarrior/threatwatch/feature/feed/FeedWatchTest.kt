package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import io.github.darkpandawarrior.threatwatch.core.designsystem.testing.TestTheme
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Watch
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.DataException
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.Section
import io.github.darkpandawarrior.threatwatch.core.testing.card
import io.github.darkpandawarrior.threatwatch.core.uitest.sketchCount
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the main feed shows above and over its list: the status word, the masthead's scene and the Watch button. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class FeedWatchTest {
    @get:Rule val rule = createComposeRule()

    private val day = Instant.parse("2026-12-22T09:00:00Z")
    private val rows: List<FeedRow> =
        listOf<FeedRow>(FeedRow.Day(day.atZone(ZoneOffset.UTC).toLocalDate())) +
            List(20) { FeedRow.Story(card("k$it", "Story $it").copy(publishedAt = day), day.atZone(ZoneOffset.UTC).toLocalDate()) }
    private val sections = SectionsState.Loaded(listOf(Section("ransomware_activity", "Ransomware Activity")))

    private var filters by mutableStateOf(FeedFilters())
    private var section by mutableStateOf<String?>(null)
    private var refresh by mutableStateOf<LoadState>(LoadState.NotLoading(false))
    private var stories by mutableStateOf(rows)
    private var watched: Watch? = null

    private fun show(
        query: String = "",
        offlineSince: Instant? = null,
    ) {
        // One flow for the whole test, as a real pager is: a reload keeps what is already on screen.
        val pages = MutableStateFlow(PagingData.empty<FeedRow>())
        rule.setContent {
            LaunchedEffect(stories, refresh) {
                val rest = LoadState.NotLoading(endOfPaginationReached = true)
                pages.value = PagingData.from(stories, LoadStates(refresh, rest, rest))
            }
            TestTheme {
                FeedScreen(
                    items = pages.collectAsLazyPagingItems(),
                    initialQuery = query,
                    total = 80,
                    offlineSince = offlineSince,
                    sections = sections,
                    selectedSection = section,
                    onQueryChange = {},
                    onSectionSelected = { section = it },
                    onRetrySections = {},
                    onOpenStory = {},
                    filters = filters,
                    onFiltersChange = { filters = it },
                    now = { day },
                    onWatch = { watched = it },
                )
            }
        }
        rule.waitForIdle()
    }

    private fun count(text: String) = rule.onAllNodes(hasText(text)).fetchSemanticsNodes().size

    private fun watchButtons() = rule.onAllNodes(hasContentDescription("Watch")).fetchSemanticsNodes().size

    /** Whether the button is showing its word, which screen readers are not given. */
    private fun watchWords() = rule.onAllNodes(hasText("Watch"), useUnmergedTree = true).fetchSemanticsNodes().size

    private fun counted() = rule.onAllNodes(hasContentDescription("80 stories")).fetchSemanticsNodes().size

    @Test
    fun theStageBelongsToTheWholeFeedOnly() {
        show()
        assertEquals(1, rule.sketchCount("sketch:full"))

        filters = FeedFilters(ransomware = true)
        rule.waitForIdle()
        assertEquals(0, rule.sketchCount("sketch:full"), "a filter takes the stage down")

        filters = FeedFilters()
        section = "ransomware_activity"
        rule.waitForIdle()
        assertEquals(0, rule.sketchCount("sketch:full"), "so does a section")
    }

    @Test
    fun aSearchTakesTheStageDownToo() {
        show(query = "vpn")
        assertEquals(0, rule.sketchCount("sketch:full"))
        assertEquals(0, watchButtons(), "a search alone is not something to watch")
    }

    @Test
    fun watchComesWithAFilterAndLeavesWithIt() {
        show()
        assertEquals(0, watchButtons())

        filters = FeedFilters(ransomware = true)
        rule.waitForIdle()
        assertEquals(0, watchButtons(), "a subscription has no ransomware switch")

        section = "ransomware_activity"
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Watch").assertIsDisplayed().performClick()
        assertEquals("Ransomware Activity", watched?.seed?.name)
        assertEquals(mapOf("categories" to listOf("ransomware_activity")), watched?.seed?.filters)

        section = null
        filters = FeedFilters()
        rule.waitForIdle()
        assertEquals(0, watchButtons())
    }

    @Test
    fun aScrolledListShrinksWatchToItsIconAndStacksScrollToTopAboveIt() {
        section = "ransomware_activity"
        show()
        assertEquals(1, watchWords(), "with its word at the top")

        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(10)
        rule.waitForIdle()

        assertEquals(0, watchWords(), "the word goes")
        val watch = rule.onNodeWithContentDescription("Watch").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val top = rule.onNodeWithContentDescription("Scroll to top").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(top.bottom <= watch.top, "scroll to top $top sits above Watch $watch")
    }

    /** The test theme has the app's reduced motion on and the system's off, as with the in-app setting. */
    @Test
    fun underReducedMotionWatchShrinksAtOnce() {
        section = "ransomware_activity"
        show()

        rule.mainClock.autoAdvance = false
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(10)
        repeat(3) { rule.mainClock.advanceTimeByFrame() }

        assertEquals(0, watchWords(), "no collapse left to play")
    }

    @Test
    fun aFailedRefreshSaysNotUpdatedAndKeepsSayingItWhileReloading() {
        show()
        assertEquals(1, count("LIVE"))

        refresh = LoadState.Error(DataException(DataError.Network.NoConnection))
        rule.waitForIdle()
        assertEquals(1, count("NOT UPDATED"))
        assertEquals(0, count("LIVE"))
        assertEquals(1, counted())

        refresh = LoadState.Loading
        rule.waitForIdle()
        assertEquals(1, count("NOT UPDATED"))
        assertEquals(0, count("LIVE"))
    }

    @Test
    fun withNothingToShowTheWordSaysWhyAndNothingIsCounted() {
        stories = emptyList()
        refresh = LoadState.Loading
        show()
        assertEquals(1, count("LOADING"))
        assertEquals(0, counted())

        refresh = LoadState.Error(DataException(DataError.Network.NoConnection))
        rule.waitForIdle()
        assertEquals(1, count("NOT CONNECTED"))

        refresh = LoadState.Error(DataException(DataError.Network.Server(500)))
        rule.waitForIdle()
        assertEquals(1, count("NOT LOADED"))
        assertEquals(0, count("LIVE"))
        assertEquals(0, counted())
    }

    @Test
    fun aSavedCopySaysSaved() {
        refresh = LoadState.Error(DataException(DataError.Network.NoConnection))
        show(offlineSince = day)
        assertEquals(1, rule.onAllNodes(hasText("SAVED", substring = true)).fetchSemanticsNodes().size)
        assertEquals(0, count("LIVE"))
        assertEquals(1, counted())
    }
}
