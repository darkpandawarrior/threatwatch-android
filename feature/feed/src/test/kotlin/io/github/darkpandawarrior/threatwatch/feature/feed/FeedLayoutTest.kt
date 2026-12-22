package io.github.darkpandawarrior.threatwatch.feature.feed

import android.app.Application
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.height
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.test.core.app.ApplicationProvider
import androidx.activity.FullyDrawnReporter
import androidx.activity.FullyDrawnReporterOwner
import androidx.activity.compose.LocalFullyDrawnReporterOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import io.github.darkpandawarrior.threatwatch.core.designsystem.testing.TestTheme
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.LiveState
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.DataException
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.Section
import io.github.darkpandawarrior.threatwatch.core.testing.card
import io.github.darkpandawarrior.threatwatch.core.uitest.Variant
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.pagingItemsOf
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import io.github.darkpandawarrior.threatwatch.core.uitest.sketchCount
import kotlin.test.assertNotEquals
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.ZoneOffset
import java.util.TimeZone
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** How the feed fits its window, and what it keeps when it leaves the screen and comes back. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class FeedLayoutTest {
    @get:Rule val rule = createComposeRule()

    private val zone = TimeZone.getDefault()

    @Before
    fun fixZone() = TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.UTC))

    @After
    fun restoreZone() = TimeZone.setDefault(zone)

    private val now = Instant.parse("2026-12-22T12:00:00Z")
    private val day = now.atZone(ZoneOffset.UTC).toLocalDate()
    private val rows: List<FeedRow> =
        listOf<FeedRow>(FeedRow.Day(day)) + List(20) { FeedRow.Story(card("k$it").copy(publishedAt = now.minusSeconds(3_600)), day) }
    private val sections = SectionsState.Loaded(listOf(Section("ransomware_activity", "Ransomware Activity")))
    private var refresh by mutableStateOf<LoadState>(LoadState.NotLoading(true))
    private var stories by mutableStateOf(rows)
    private var savedAt by mutableStateOf<Instant?>(null)
    private var section by mutableStateOf<String?>(null)
    private var retried = 0
    private var filters by mutableStateOf(FeedFilters())

    /** The list the server answers with once the reader has asked for something else. */
    private val other: List<FeedRow> =
        listOf<FeedRow>(FeedRow.Day(day)) + List(12) { FeedRow.Story(card("n$it").copy(publishedAt = now.minusSeconds(3_600)), day) }

    /** One paged list for the life of the screen, as the ViewModel gives it, with what it holds replaced. */
    private val pages = MutableStateFlow(PagingData.from(rows))

    private var asked by mutableStateOf<FeedQuery?>(null)

    @Composable
    private fun NarrowableFeed() =
        FeedScreen(
            items = pages.collectAsLazyPagingItems(),
            initialQuery = "",
            total = 80,
            offlineSince = null,
            sections = sections,
            selectedSection = section,
            onQueryChange = {},
            onSectionSelected = {
                section = it
                pages.value = PagingData.from(other)
            },
            filters = filters,
            onFiltersChange = {
                filters = it
                pages.value = PagingData.from(other)
            },
            asked = asked,
            onRetrySections = {},
            onOpenStory = {},
            now = { now },
        )

    @Composable
    private fun Feed() =
        FeedScreen(
            items = pagingItemsOf(stories, refresh = refresh),
            initialQuery = "",
            total = 80,
            offlineSince = savedAt,
            sections = sections,
            selectedSection = null,
            onQueryChange = {},
            onSectionSelected = {},
            onRetrySections = { retried++ },
            onOpenStory = {},
            onOpenSettings = {},
            now = { now },
            live = LiveState(lastSuccessAt = now.minusSeconds(12)),
        )

    /** The feed in what is left of the window over the bottom bar and under the status bar. */
    @Composable
    private fun FeedOverTheBottomBar() =
        Column {
            androidx.compose.foundation.layout.Box(Modifier.weight(1f)) { Feed() }
            Spacer(Modifier.fillMaxWidth().height(104.dp))
        }

    private fun list() = rule.onNode(hasScrollToIndexAction())

    private fun stories() = rule.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasTestTag("feed-story")))

    private fun title() = rule.onNodeWithText("Threat feed")

    /** The box by either of its hints: a narrow one at large text has the short one. */
    private fun searchBox() = rule.onNode(hasText("Search stories") or hasText("Search"))

    /** Every story card composed, with where it sits. */
    private fun onScreen() =
        rule.onAllNodes(hasText("Title k", substring = true)).fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].toString() to it.positionInRoot }

    private fun aStoryShowsAndTheListScrolls() {
        rule.setScreen { FeedOverTheBottomBar() }
        rule.waitForIdle()
        rule.onNodeWithText("Title k0").assertIsDisplayed()

        list().performTouchInput { swipeUp() }
        list().performTouchInput { swipeUp() }
        rule.waitForIdle()

        rule.onNodeWithText("Title k0").assertIsNotDisplayed()
        searchBox().assertIsNotDisplayed()
    }

    @Test
    @Config(qualifiers = "w384dp-h832dp-mdpi")
    fun theSearchHintIsNeverCut() {
        val host = rule.setScreen { Feed() }
        val context = ApplicationProvider.getApplicationContext<Application>()
        val long = context.getString(R.string.feed_search_hint)
        val short = context.getString(R.string.feed_search_hint_short)
        Variant.entries.forEach { variant ->
            host.variant = variant
            rule.waitForIdle()
            // At large text a phone has no room for the long hint without making it smaller than the chips.
            val shown = if (variant == Variant.DarkLarge) short else long
            val laid = mutableListOf<TextLayoutResult>()
            rule.onNodeWithText(shown, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(laid) }
            assertEquals(false, laid.single().isLineEllipsized(0), "cut in $variant")
            assertTrue(laid.single().layoutInput.style.fontSize.value >= CHIP_TEXT_SP, "the search hint is smaller than the chips in $variant")
        }
    }

    @Test
    @Config(qualifiers = "w832dp-h384dp-land-mdpi")
    fun inLandscapeAStoryShowsAndTheListScrolls() = aStoryShowsAndTheListScrolls()

    /** A phone on its side with a story pane: the list has a narrow part of a wide, short window. */
    @Test
    @Config(qualifiers = "w915dp-h411dp-land-mdpi")
    fun inANarrowPaneOfAShortWindowTheTitleAndTheSearchHintAreWhole() {
        val host = rule.setScreen { Box(Modifier.width(345.dp)) { Feed() } }
        val hint = ApplicationProvider.getApplicationContext<Application>().getString(R.string.feed_search_hint)
        Variant.entries.forEach { variant ->
            host.variant = variant
            rule.waitForIdle()
            fun laid(text: String) =
                mutableListOf<TextLayoutResult>()
                    .also { out -> rule.onNodeWithText(text, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(out) } }
                    .single()
            assertEquals(1, laid("Threat feed").lineCount, "the title is broken in $variant")
            // At large text the long hint does not fit here: a shorter one, not a size under the chips'.
            val shown = if (variant == Variant.DarkLarge) "Search" else hint
            assertEquals(false, laid(shown).isLineEllipsized(0), "the search hint is cut in $variant")
            assertTrue(laid(shown).layoutInput.style.fontSize.value >= CHIP_TEXT_SP, "the search hint is smaller than the chips in $variant")
        }
        rule.captureVariants(host, "feed_sideways_pane")
    }

    @Test
    @Config(qualifiers = "w915dp-h411dp-land-mdpi")
    fun inANarrowPaneOfAShortWindowAStoryShowsAndTheListScrolls() {
        rule.setScreen { Box(Modifier.width(345.dp)) { Feed() } }.variant = Variant.DarkLarge
        rule.waitForIdle()

        list().performTouchInput { swipeUp() }
        list().performTouchInput { swipeUp() }
        rule.waitForIdle()

        searchBox().assertIsNotDisplayed()
        val cards = rule.onAllNodesWithTag("feed-story").fetchSemanticsNodes()
        assertTrue(cards.any { it.boundsInRoot.height >= it.size.height }, "no whole story once the header is gone")
    }

    @Test
    @Config(qualifiers = "w393dp-h400dp-mdpi")
    fun inHalfASplitScreenAStoryShowsAndTheListScrolls() = aStoryShowsAndTheListScrolls()

    @Test
    @Config(qualifiers = "w832dp-h384dp-land-mdpi")
    fun aShortWindowInPictures() {
        val host = rule.setScreen { Feed() }
        rule.waitForIdle()
        rule.onNodeWithText("Title k0").assertIsDisplayed()
        rule.captureVariants(host, "feed_landscape")
    }

    @Test
    @Config(qualifiers = "w832dp-h384dp-land-mdpi")
    fun inAShortWindowTheRetryCanStillBeReached() {
        stories = emptyList()
        refresh = LoadState.Error(DataException(DataError.Network.Server(500)))
        rule.setScreen { FeedOverTheBottomBar() }
        rule.waitForIdle()
        rule.onNodeWithText("Try again").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun onATallWindowTheSlimBarAndTheSearchBoxStayWhileTheDialScrollsAway() {
        rule.setScreen { Feed() }
        rule.waitForIdle()
        list().performTouchInput { swipeUp() }
        rule.waitForIdle()

        rule.onNodeWithTag("watch-dial").assertIsNotDisplayed()
        title().assertIsDisplayed()
        searchBox().assertIsDisplayed()

        list().performTouchInput { swipeDown() }
        list().performTouchInput { swipeDown() }
        rule.waitForIdle()
        rule.onNodeWithTag("watch-dial").assertIsDisplayed()
    }

    @Test
    fun onATallWindowTheLeadStoryShowsWithoutScrolling() {
        rule.setScreen { FeedOverTheBottomBar() }
        rule.waitForIdle()
        rule.onNodeWithText("Glance k0").assertIsDisplayed()
        val dial = rule.onNodeWithTag("watch-dial").fetchSemanticsNode().size.height
        assertTrue(dial <= 852 * 2 / 5, "the dial takes $dial of 852")
    }

    @Test
    fun theHeaderKeepsOneHeightThroughEveryStatus() {
        stories = emptyList()
        refresh = LoadState.Loading
        rule.setScreen { Feed() }
        rule.waitForIdle()
        val whileLoading = searchBox().fetchSemanticsNode().positionInRoot.y

        stories = rows
        refresh = LoadState.NotLoading(true)
        rule.waitForIdle()
        assertEquals(whileLoading, searchBox().fetchSemanticsNode().positionInRoot.y, "with stories")

        refresh = LoadState.Error(DataException(DataError.Network.NoConnection))
        rule.waitForIdle()
        assertEquals(whileLoading, searchBox().fetchSemanticsNode().positionInRoot.y, "not updated")
        assertTrue(whileLoading <= 370f, "the bar and the dial leave room below, the search box starts at $whileLoading")
    }

    /** The longest status with its count, at double text, still fits on the one line. */
    @Test
    fun atLargeTextASavedCopyDoesNotGrowTheHeader() {
        stories = emptyList()
        refresh = LoadState.Loading
        rule.setScreen { Feed() }.variant = Variant.DarkLarge
        rule.waitForIdle()
        val whileLoading = searchBox().fetchSemanticsNode().positionInRoot.y

        stories = rows
        refresh = LoadState.NotLoading(true)
        savedAt = Instant.parse("2026-12-22T10:30:00Z")
        rule.waitForIdle()

        assertEquals(whileLoading, searchBox().fetchSemanticsNode().positionInRoot.y)
    }

    @Test
    fun theHeaderDrawsNoScene() {
        rule.setScreen { Feed() }
        rule.waitForIdle()
        assertEquals(0, rule.sketchCount("sketch:full"))
        assertEquals(0, rule.sketchCount("sketch:ornament"))
        rule.onNodeWithContentDescription("Settings").assertIsDisplayed()
    }

    @Test
    fun theListAndTheHeaderComeBackAsTheyWereLeft() {
        val restoration = StateRestorationTester(rule)
        restoration.setContent { TestTheme { Feed() } }
        rule.waitForIdle()
        list().performTouchInput { swipeUp() }
        list().performTouchInput { swipeUp() }
        rule.waitForIdle()
        rule.onNodeWithTag("watch-dial").assertIsNotDisplayed()
        val reading = onScreen()
        assertTrue(reading.isNotEmpty())

        restoration.emulateSavedInstanceStateRestore()
        rule.waitForIdle()

        rule.onNodeWithTag("watch-dial").assertIsNotDisplayed()
        assertEquals(reading, onScreen())
    }

    @Test
    fun aSectionChosenFromDownTheListStartsAtItsTop() {
        rule.setScreen { NarrowableFeed() }
        rule.waitForIdle()
        stories().performScrollToIndex(15)
        rule.waitForIdle()

        rule.onNode(hasText("Ransomware Activity") and isSelectable()).performClick()
        rule.waitForIdle()

        rule.onNodeWithText("Title n0").assertIsDisplayed()
        rule.onNodeWithText("Today").assertIsDisplayed()
    }

    @Test
    fun filtersChangedFromDownTheListStartItsTop() {
        filters = FeedFilters(ransomware = true)
        rule.setScreen { NarrowableFeed() }
        rule.waitForIdle()
        stories().performScrollToIndex(15)
        rule.waitForIdle()

        rule.onNodeWithText("Clear all").performClick()
        rule.waitForIdle()

        rule.onNodeWithText("Title n0").assertIsDisplayed()
    }

    /** Coming back from a story, a rotation or a death of the process is not a change: the place is kept. */
    @Test
    fun aNarrowedListComesBackWhereItWas() {
        section = "ransomware_activity"
        val restoration = StateRestorationTester(rule)
        restoration.setContent { TestTheme { NarrowableFeed() } }
        rule.waitForIdle()
        stories().performScrollToIndex(12)
        rule.waitForIdle()
        val reading = onScreen()

        restoration.emulateSavedInstanceStateRestore()
        rule.waitForIdle()

        assertEquals(reading, onScreen())
    }

    /**
     * A dial pings what is newer than what it first held. Search words reach the server after a pause, so a dial
     * started on the words alone would first hold the old results and ping the new ones: it starts with the
     * query that was asked.
     */
    @Test
    fun theDialStartsAgainWhenTheQueryIsAskedNotWhileItIsTyped() {
        asked = FeedQuery()
        rule.setScreen { NarrowableFeed() }
        rule.waitForIdle()
        fun dial() = rule.onAllNodesWithTag("watch-dial").fetchSemanticsNodes().single().id
        val before = dial()

        rule.onAllNodes(hasSetTextAction())[0].performTextInput("qilin")
        rule.waitForIdle()
        assertEquals(before, dial(), "typed, not yet asked")

        asked = FeedQuery(text = "qilin")
        rule.waitForIdle()
        assertNotEquals(before, dial(), "asked")
    }

    /** A pull down the middle of what is under the search box, where a list or a message would be. */
    private fun pull() {
        rule.onRoot().performTouchInput { swipe(Offset(centerX, height * 0.6f), Offset(centerX, height * 0.95f)) }
        rule.waitForIdle()
    }

    private fun aPullAsksAgain(state: LoadState) {
        stories = emptyList()
        refresh = state
        rule.setScreen { Feed() }
        rule.waitForIdle()
        pull()
        assertEquals(1, retried, "a pull asks for the list again")
    }

    @Test
    fun anEmptyFeedCanBePulledToRefresh() = aPullAsksAgain(LoadState.NotLoading(true))

    @Test
    fun anErrorCanBePulledToRefresh() = aPullAsksAgain(LoadState.Error(DataException(DataError.Network.Server(500))))

    @Test
    fun theOfflineScreenCanBePulledToRefresh() = aPullAsksAgain(LoadState.Error(DataException(DataError.Network.NoConnection)))

    @Test
    @Config(fontScale = 2f)
    fun atTwiceTheTextSizeTheRetryCanBeReachedWhole() {
        stories = emptyList()
        refresh = LoadState.Error(DataException(DataError.Network.NoConnection))
        rule.setScreen { FeedOverTheBottomBar() }
        rule.waitForIdle()
        val retry = rule.onNodeWithText("Try again")
        retry.performScrollTo()
        val button = retry.getUnclippedBoundsInRoot()
        val screen = rule.onRoot().getUnclippedBoundsInRoot().bottom - 104.dp
        assertTrue(button.height >= 40.dp, "the button is ${button.height} high")
        assertTrue(button.bottom <= screen, "the button ends at ${button.bottom}, the list at $screen")
    }

    @Test
    fun theFeedReportsItselfDrawnOnceThereIsSomethingToRead() {
        var reports = 0
        val owner =
            object : FullyDrawnReporterOwner {
                override val fullyDrawnReporter = FullyDrawnReporter(Runnable::run) { reports++ }
            }
        stories = emptyList()
        refresh = LoadState.Loading
        rule.setScreen { CompositionLocalProvider(LocalFullyDrawnReporterOwner provides owner) { Feed() } }
        rule.waitForIdle()
        assertEquals(0, reports, "still loading")

        stories = rows
        refresh = LoadState.NotLoading(true)
        rule.waitForIdle()
        assertEquals(1, reports)
    }

    private companion object {
        /** The label size the section chips use. */
        const val CHIP_TEXT_SP = 14f
    }
}
