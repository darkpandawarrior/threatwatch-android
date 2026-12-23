package io.github.darkpandawarrior.threatwatch.feature.feed

import io.github.darkpandawarrior.threatwatch.core.designsystem.component.AskSheet
import androidx.test.espresso.Espresso
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import android.os.Looper
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.FilterSheetContent
import io.github.darkpandawarrior.threatwatch.core.domain.LiveState
import io.github.darkpandawarrior.threatwatch.core.model.Confidence
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.DataException
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.PublishedRange
import io.github.darkpandawarrior.threatwatch.core.model.Section
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.uitest.assertSketchBudget
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.pagingItemsOf
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import io.github.darkpandawarrior.threatwatch.core.uitest.sketchCount
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.TimeZone
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class FeedScreenTest {
    @get:Rule val rule = createComposeRule()

    private val ask = AskOnScreen()

    private val zone = TimeZone.getDefault()

    // Day headings and clock times depend on the zone, so the pictures are taken in one.
    @Before
    fun fixZone() = TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.UTC))

    @After
    fun restoreZone() = TimeZone.setDefault(zone)

    private val now = Instant.parse("2026-12-22T12:00:00Z")

    private val sections =
        SectionsState.Loaded(
            listOf(Section("ransomware_activity", "Ransomware Activity"), Section("notable_vulnerabilities", "Notable Vulnerabilities"), Section("incidents_and_breaches", "Incidents and Breaches")),
        )

    private val glances =
        listOf(
            "A signed driver switches off endpoint tools before the hypervisors are encrypted.",
            "Unpatched gateways hand attackers a way in without a password.",
            "Clinics moved to paper while the intrusion was contained.",
            "New domains appear faster than block lists can follow.",
        )

    private fun story(
        n: Int,
        section: String = "Ransomware Activity",
    ) = StoryCard(
        activityKey = "k$n",
        title = listOf("Qilin affiliates pivot to ESXi with a signed driver", "Edge VPN zero-day exploited against government networks", "Hospital network confirms outage after intrusion", "Phishing kit rotates domains every hour")[n % 4],
        atAGlance = glances[n % 4],
        // Two a day: today, yesterday, then the 20th.
        publishedAt = now.minus(Duration.ofHours(24L * (n / 2) + 2L + n % 2)).minusSeconds(30),
        sectionLabel = section,
        readTimeMinutes = 3 + n % 3,
    )

    private val stories = List(6) { story(it, if (it % 2 == 0) "Ransomware Activity" else "Notable Vulnerabilities") }

    private fun rows(cards: List<StoryCard>): List<FeedRow> =
        cards.groupBy { it.publishedAt.atZone(ZoneOffset.UTC).toLocalDate() }.flatMap { (day, onDay) ->
            listOf(FeedRow.Day(day)) + onDay.map { FeedRow.Story(it, day) }
        }

    @Composable
    private fun Screen(
        items: androidx.paging.compose.LazyPagingItems<FeedRow>,
        query: String = "",
        offlineSince: Instant? = null,
        onOpenSettings: (() -> Unit)? = {},
        onOpen: (StoryCard) -> Unit = {},
        filters: FeedFilters = FeedFilters(),
        selectedSection: String? = null,
        clock: () -> Instant = { now },
        live: LiveState = LiveState(lastSuccessAt = now.minusSeconds(12)),
    ) = ask.Host {
        FeedScreen(
            items = items,
            initialQuery = query,
            total = 80,
            offlineSince = offlineSince,
            sections = sections,
            selectedSection = selectedSection,
            onQueryChange = {},
            onSectionSelected = {},
            onRetrySections = {},
            onOpenStory = onOpen,
            onOpenSettings = onOpenSettings,
            filters = filters,
            now = clock,
            live = live,
            loadedAt = now.minusSeconds(60),
        )
    }

    /** A reload that fails fast can be over before the screen has seen it start: it goes straight to the failure. */
    @Test
    fun aPullThatFailsBeforeItIsSeenLoadingTakesTheSpinnerAway() {
        fun list(refresh: LoadState) =
            PagingData.from(
                rows(stories),
                sourceLoadStates = LoadStates(refresh, prepend = LoadState.NotLoading(true), append = LoadState.NotLoading(true)),
            )
        val pages = MutableStateFlow(list(LoadState.NotLoading(false)))
        rule.setScreen { Screen(pages.collectAsLazyPagingItems()) }
        rule.waitForIdle()
        val spinner = hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate) and !hasAnyAncestor(hasScrollToIndexAction())

        rule.mainClock.autoAdvance = false
        rule.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasTestTag("feed-story"))).performTouchInput { swipeDown() }
        rule.mainClock.advanceTimeBy(500)
        rule.onNode(spinner).assertExists()

        pages.value = list(LoadState.Error(IOException("no connection")))
        // Paging takes the new list on the main looper, which the test clock does not turn.
        shadowOf(Looper.getMainLooper()).idle()
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNodeWithText("Showing what is already loaded", substring = true).assertIsDisplayed()

        rule.onNode(spinner).assertDoesNotExist()
    }

    @Test
    fun contentShowsAtLeastThreeCardsAndNoScene() {
        val host = rule.setScreen { Screen(pagingItemsOf(rows(stories))) }
        rule.waitForIdle()
        rule.onNodeWithText("Now").assertIsDisplayed()
        val cards = stories.map { it.title }.distinct().sumOf { rule.onAllNodesWithText(it).fetchSemanticsNodes().size }
        assertTrue(cards >= 3, "393x852dp shows $cards stories, the target is 3")
        rule.onNode(hasText("Today") and isHeading()).assertIsDisplayed()
        assertEquals(0, rule.sketchCount("sketch:full"), "the header draws none")
        assertEquals(0, rule.sketchCount("sketch:mini"), "the mini slot is free")
        rule.captureVariants(host, "feed_content")
    }

    @Test
    fun tappingACardOpensIt() {
        var opened: StoryCard? = null
        rule.setScreen { Screen(pagingItemsOf(rows(stories)), onOpen = { opened = it }) }
        rule.waitForIdle()
        rule.onAllNodesWithText(glances[0])[0].performClick()
        assertEquals("k0", opened?.activityKey)
    }

    /** Back with the Ask sheet open, where search now is, closes the sheet and leaves Now up. */
    @Test
    fun backWithTheAskSheetOpenClosesItAndKeepsNow() {
        var open by mutableStateOf(true)
        rule.setScreen {
            Screen(pagingItemsOf(rows(stories)))
            if (open) AskSheet({ emptyList() }) { open = false }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("command-field").assertExists()

        Espresso.pressBack()
        rule.waitForIdle()

        rule.onNodeWithTag("command-field").assertDoesNotExist()
        rule.onNodeWithText("Now").assertIsDisplayed()
    }

    @Test
    fun theSettingsGearIsThereWhenTheHostProvidesIt() {
        var opened = 0
        rule.setScreen { Screen(pagingItemsOf(rows(stories)), onOpenSettings = { opened++ }) }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Settings").performClick()
        assertEquals(1, opened)
    }

    @Test
    fun theFirstLoadShowsTheBugHuntAndTwoSkeletonsAsTheOneFullScene() {
        val host = rule.setScreen { Screen(pagingItemsOf(emptyList<FeedRow>(), refresh = LoadState.Loading)) }
        rule.waitForIdle()
        assertEquals(1, rule.sketchCount("sketch:full"))
        rule.assertSketchBudget()
        rule.captureVariants(host, "feed_loading")
    }

    @Test
    @Config(fontScale = 2f)
    fun atTwiceTheTextSizeTheClearButtonIsWhollyOnScreenWithoutScrolling() {
        rule.setScreen { Screen(pagingItemsOf(emptyList<FeedRow>()), query = "zzz") }
        rule.waitForIdle()
        // Squeezed into what was left it was a sliver: a whole button is at least 40dp high.
        val button = rule.onNodeWithText("Clear search").getUnclippedBoundsInRoot()
        val screen = rule.onRoot().getUnclippedBoundsInRoot().bottom
        assertTrue(button.height >= 40.dp, "the button is ${button.height} high")
        assertTrue(button.bottom <= screen, "the button ends at ${button.bottom}, the screen at $screen")
    }

    /** A long search makes a long title: whatever does not fit can still be scrolled to. */
    @Test
    @Config(fontScale = 2f)
    fun atTwiceTheTextSizeAMessageThatDoesNotFitScrolls() {
        rule.setScreen { Screen(pagingItemsOf(emptyList<FeedRow>()), query = "a ransomware crew with a very long name that fills several lines of the title ".repeat(3)) }
        rule.waitForIdle()
        rule.onNodeWithText("Clear search").performScrollTo()
        val bottom = rule.onNodeWithText("Clear search").getUnclippedBoundsInRoot().bottom
        val screen = rule.onRoot().getUnclippedBoundsInRoot().bottom
        assertTrue(bottom <= screen, "the button ends at $bottom, the screen at $screen")
    }

    /** Signing out empties the saved feed and forgets when the server last answered. */
    @Test
    fun afterSignOutTheHeaderSaysSoAndIsNotLoading() {
        rule.setScreen { Screen(pagingItemsOf(emptyList<FeedRow>()), live = LiveState(signedOut = true)) }
        rule.waitForIdle()
        rule.onNodeWithText("SIGNED OUT").assertIsDisplayed()
        rule.onNodeWithText("LOADING").assertDoesNotExist()
        rule.onNodeWithText("You are signed out").assertExists()
        rule.onNodeWithText("No stories yet").assertDoesNotExist()
    }

    @Test
    fun aSearchWithNoResultsShowsTheDetectiveAndAClearButton() {
        val host = rule.setScreen { Screen(pagingItemsOf(emptyList<FeedRow>()), query = "zzz") }
        rule.waitForIdle()
        rule.onNodeWithText("Clear search").assertIsDisplayed()
        assertEquals(1, rule.sketchCount("sketch:full"))
        rule.assertSketchBudget()
        rule.captureVariants(host, "feed_empty_search")
    }

    @Test
    fun aFailedFirstLoadShowsTheWireFixerAndARetry() {
        val host = rule.setScreen { Screen(pagingItemsOf(emptyList<FeedRow>(), refresh = LoadState.Error(IllegalStateException("boom")))) }
        rule.waitForIdle()
        rule.onNodeWithText("Try again").assertIsDisplayed()
        assertEquals(1, rule.sketchCount("sketch:full"))
        rule.assertSketchBudget()
        rule.captureVariants(host, "feed_error")
    }

    @Test
    fun noNetworkWithNothingSavedIsTheOfflineScreenWithTheWireFixer() {
        rule.setScreen { Screen(pagingItemsOf(emptyList<FeedRow>(), refresh = LoadState.Error(DataException(DataError.Network.NoConnection)))) }
        rule.waitForIdle()
        rule.onNodeWithText("You are offline").assertIsDisplayed()
        rule.onNodeWithText("Check your connection and try again.").assertIsDisplayed()
        rule.assertSketchBudget()
    }

    @Test
    fun aSavedCopyShowsTheOfflineBannerWithTheUmbrellaMini() {
        val host =
            rule.setScreen {
                Screen(
                    pagingItemsOf(rows(stories), refresh = LoadState.Error(IOException("down"))),
                    offlineSince = Instant.parse("2026-12-22T08:30:00Z"),
                )
            }
        rule.waitForIdle()
        assertEquals(1, rule.sketchCount("sketch:mini"), "the umbrella is the one mini")
        assertEquals(0, rule.sketchCount("sketch:full"))
        rule.assertSketchBudget()
        rule.captureVariants(host, "feed_offline")
    }

    @Composable
    private fun SavedCopy(
        since: Instant,
        clock: () -> Instant = { now },
    ) = Screen(pagingItemsOf(rows(stories), refresh = LoadState.Error(IOException("down"))), offlineSince = since, clock = clock)

    private val header = hasText("SAVED", substring = true)
    private val banner = hasText("showing stories from", substring = true)

    private fun says(
        line: SemanticsMatcher,
        words: String,
    ) = rule.onAllNodes(line and hasText(words, substring = true)).fetchSemanticsNodes().size

    /** Without the date, yesterday's copy reads like today's. */
    @Test
    fun aSavedCopyFromAnotherDaySaysItsDate() {
        val host = rule.setScreen { SavedCopy(Instant.parse("2026-12-21T08:30:00Z")) }
        rule.waitForIdle()
        assertEquals(1, says(header, "Dec 21, 2026"), "header")
        assertEquals(1, says(banner, "Dec 21, 2026"), "banner")
        rule.captureVariants(host, "feed_offline_older")
    }

    @Test
    fun aSavedCopyFromTodayGivesTheTimeAlone() {
        rule.setScreen { SavedCopy(Instant.parse("2026-12-22T08:30:00Z")) }
        rule.waitForIdle()
        assertEquals(1, says(header, "8:30"), "header")
        assertEquals(1, says(banner, "8:30"), "banner")
        assertEquals(0, says(header, "Dec"), "header")
        assertEquals(0, says(banner, "Dec"), "banner")
    }

    /** Midnight is the phone's: 18:30 UTC in India. The screen stays up across it and nothing reloads. */
    @Test
    fun atMidnightInThePhonesZoneTodaysCopyGetsItsDate() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"))
        var clock = Instant.parse("2026-12-21T18:29:30Z")
        rule.setScreen { SavedCopy(Instant.parse("2026-12-21T18:29:00Z")) { clock } }
        rule.waitForIdle()
        assertEquals(0, says(header, "Dec"), "header before midnight")
        assertEquals(0, says(banner, "Dec"), "banner before midnight")

        clock = Instant.parse("2026-12-21T18:30:05Z")
        rule.mainClock.advanceTimeBy(2_000)
        rule.waitForIdle()

        assertEquals(1, says(header, "Dec 21, 2026"), "header after midnight")
        assertEquals(1, says(banner, "Dec 21, 2026"), "banner after midnight")
    }

    @Test
    @Config(fontScale = 2f)
    fun atTwiceTheTextSizeTheDateIsWholeInTheHeaderAndTheBanner() {
        rule.setScreen { SavedCopy(Instant.parse("2026-12-21T08:30:00Z")) }
        rule.waitForIdle()
        val screen = rule.onRoot().getUnclippedBoundsInRoot()
        listOf(header, banner).forEach { line ->
            val node = rule.onNode(line and hasText("Dec 21, 2026", substring = true), useUnmergedTree = true)
            node.assertIsDisplayed()
            val bounds = node.getUnclippedBoundsInRoot()
            assertTrue(bounds.left >= screen.left && bounds.right <= screen.right, "off the side: $bounds in $screen")
            val laid = mutableListOf<TextLayoutResult>()
            node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(laid) }
            val text = laid.single()
            val last = text.lineCount - 1
            assertEquals(text.layoutInput.text.length, text.getLineEnd(last, visibleEnd = true), "loses its end")
            assertTrue(text.getLineBottom(last) <= text.size.height + 1, "cut at the bottom: ${text.size}")
            assertTrue((0..last).all { text.getLineRight(it) - text.getLineLeft(it) <= text.size.width + 1 }, "cut at the side: ${text.size}")
        }
    }

    @Test
    fun aFailedNextPageKeepsTheListAndOffersARetry() {
        rule.setScreen { Screen(pagingItemsOf(rows(stories), append = LoadState.Error(IOException("page")))) }
        rule.waitForIdle()
        rule.onAllNodesWithText(glances[0])[0].assertIsDisplayed()
        rule.assertSketchBudget()
    }

    @Test
    fun activeFiltersShowAsChipsOverTheList() {
        val filters = FeedFilters(ransomware = true, confidence = setOf(Confidence.High), published = PublishedRange.Within(Duration.ofDays(7)))
        val host = rule.setScreen { Screen(pagingItemsOf(rows(stories)), filters = filters) }
        rule.waitForIdle()
        assertTrue("Filter stories, 3 on" in ask.titles(rule))
        rule.onNodeWithContentDescription("Remove filter Last 7 days").assertIsDisplayed()
        rule.captureVariants(host, "feed_filtered")
    }

    @Test
    fun aSectionCanBeWatched() {
        // The server lists only the chosen section, and so does the picture.
        val host = rule.setScreen { Screen(pagingItemsOf(rows(List(6) { story(it) })), selectedSection = "ransomware_activity") }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Watch").assertIsDisplayed()
        rule.captureVariants(host, "feed_watch")
    }

    @Test
    fun theFilterSheet() {
        val filters = FeedFilters(ransomware = true, published = PublishedRange.Within(Duration.ofDays(7)), tlp = setOf(Tlp.Amber))
        val host =
            rule.setScreen {
                Surface {
                    FilterSheetContent("Filter stories", onClearAll = {}, onApply = {}, applyLabel = applyLabel(12)) {
                        FeedFilterBody(filters, onFiltersChange = {}, onOpenPicker = {}, onPickDates = {})
                    }
                }
            }
        rule.waitForIdle()
        rule.onNodeWithText("Show 12 stories").assertIsDisplayed()
        rule.captureVariants(host, "feed_filter_sheet")
    }

    @Test
    fun helpExplainsTheFeedFromTheAskSheet() = helpOpens()

    @Test
    @Config(qualifiers = "w832dp-h384dp-land-mdpi", fontScale = 2f)
    fun helpIsStillThereSidewaysAtTwiceTheTextSize() = helpOpens()

    private fun helpOpens() {
        rule.setScreen { Screen(pagingItemsOf(rows(stories))) }
        rule.waitForIdle()

        ask.run(rule, "What this screen shows")

        rule.onNodeWithText("LIVE and Checked").assertIsDisplayed()
    }
}
