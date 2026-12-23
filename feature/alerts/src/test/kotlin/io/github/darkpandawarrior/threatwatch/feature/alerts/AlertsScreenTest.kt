package io.github.darkpandawarrior.threatwatch.feature.alerts

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.uitest.sketchCount
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import io.github.darkpandawarrior.threatwatch.core.domain.WindowMatches
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.PushWindow
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class AlertsScreenTest {
    @get:Rule val rule = createComposeRule()

    private val at = Instant.parse("2026-12-22T09:00:00Z")

    /** The same under every card; only the lead story shows it. */
    private val summary = "Attackers locked file servers and posted a sample of the stolen records."

    private fun card(
        key: String,
        title: String,
        section: String,
    ) = StoryCard(key, title, summary, at.plusSeconds(600), section, 3)

    private val stories =
        listOf(
            card("k1", "Qilin hits a hospital network", "Ransomware Activity"),
            card("k2", "Edge device flaw under attack", "Notable Vulnerabilities"),
            card("k3", "Akira lists a logistics firm", "Ransomware Activity"),
        )

    private var collapsed by mutableStateOf(emptyList<String>())

    @Composable
    private fun Screen(
        shown: List<StoryCard> = stories,
        matched: Int = shown.size,
        sentAt: Instant? = at.plusSeconds(3_604),
        now: Instant = at.plusSeconds(4 * 3_600L),
        title: String? = null,
        onOpenSubscription: () -> Unit = {},
        onOpenSubscriptions: () -> Unit = {},
        onExport: (() -> Unit)? = null,
        state: AlertsState = AlertsState.Loaded(WindowMatches(PushWindow("w1", at, at.plusSeconds(3_600), matched, sentAt), shown), now),
    ) = AlertsScreen(
        state = state,
        windowId = "w1",
        onBack = {},
        onRetry = {},
        onOpenStory = {},
        zone = ZoneOffset.UTC,
        title = title,
        collapsed = collapsed,
        onExpandedChange = { section, open -> collapsed = if (open) collapsed - section else collapsed + section },
        onOpenSubscription = onOpenSubscription,
        onOpenSubscriptions = onOpenSubscriptions,
        onExport = onExport,
    )

    /** Screens are shown still in tests. This one moves, in a window that has the focus. */
    private val focused =
        object : WindowInfo {
            override val isWindowFocused = true
        }

    @Composable
    private fun Moving(content: @Composable () -> Unit) =
        CompositionLocalProvider(LocalReducedMotion provides false, LocalWindowInfo provides focused, content = content)

    @Test
    fun exportIsOfferedForAListAndNotForAnEmptyOne() {
        var shown by mutableStateOf(stories)
        var exports = 0
        rule.setScreen { Screen(shown = shown, onExport = { exports++ }) }
        rule.waitForIdle()
        rule.onNodeWithText("Export").performClick()
        assertEquals(1, exports)

        shown = emptyList()
        rule.waitForIdle()
        rule.onNodeWithText("Export").assertDoesNotExist()
    }

    /** A count on its way up would read "1 new stories". The number drawn first is the number. */
    @Test
    fun theCountIsDrawnWholeFromTheFirstFrame() {
        rule.mainClock.autoAdvance = false
        rule.setScreen { Moving { Screen() } }
        rule.mainClock.advanceTimeByFrame()
        fun drawn() = rule.onNodeWithContentDescription("3").captureToImage().toPixelMap().let { it.buffer.toList() }
        val first = drawn()

        rule.mainClock.advanceTimeBy(3_000)

        assertTrue(first == drawn(), "the count changed after it was first drawn")
    }

    private fun scrollTo(text: String) = rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText(text))

    private val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    private fun headerHeight() = rule.onNodeWithTag("alert-header").getUnclippedBoundsInRoot().let { it.bottom - it.top }

    @Test
    fun everyStoryIsThereUnderItsCategoryWithNoChips() {
        val host = rule.setScreen { Screen(title = "Incident alert") }
        rule.waitForIdle()
        rule.onNodeWithText("All 3").assertDoesNotExist()
        // The heading names the section, so the cards under it do not repeat it.
        rule.onAllNodesWithText("Ransomware Activity").assertCountEquals(1)
        rule.captureVariants(host, "alerts_grouped")
        stories.forEach {
            scrollTo(it.title)
            rule.onNodeWithText(it.title).assertExists()
        }
    }

    @Test
    fun helpExplainsTheAlert() {
        rule.setScreen { Screen() }

        rule.onNodeWithContentDescription("Help").performClick()

        rule.onNodeWithText("Which stories").assertExists()
    }

    @Test
    fun theHeaderIsOnlyWhatItSaysInWords() {
        rule.setScreen { Screen() }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("publish", substring = true, ignoreCase = true).assertDoesNotExist()
    }

    @Test
    fun aSectionHeaderCollapsesItsStoriesAndSaysSo() {
        rule.setScreen { Screen() }
        rule.waitForIdle()
        scrollTo("Ransomware Activity")
        val header = rule.onNode(hasText("Ransomware Activity") and heading)
        header.performClick()
        rule.waitForIdle()
        header.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
        rule.onNodeWithText("Qilin hits a hospital network").assertDoesNotExist()
        scrollTo("Edge device flaw under attack")
        rule.onNodeWithText("Edge device flaw under attack").assertExists()
    }

    @Test
    fun oneCategoryHasNoHeadingSoItsCardsNameTheSectionAndCannotStayFolded() {
        collapsed = listOf("Ransomware Activity")
        rule.setScreen { Screen(stories.filter { it.sectionLabel == "Ransomware Activity" }) }
        rule.waitForIdle()
        rule.onNode(hasText("Ransomware Activity") and heading).assertDoesNotExist()
        rule.onNodeWithText("Qilin hits a hospital network").assertExists()
        rule.onNodeWithText("Qilin hits a hospital network").assert(hasText("Ransomware Activity"))
    }

    @Test
    fun theHeaderSaysWhenTheRangeEndedAndHowMuchThereIsToRead() {
        rule.setScreen { Screen() }
        rule.waitForIdle()
        rule.onNodeWithText("22 Dec, 09:00 to 10:00 UTC, ended 3h ago").assertIsDisplayed()
        rule.onNodeWithText("About 9 min to read all 3 stories").assertIsDisplayed()
        rule.onNodeWithText("after this range ended", substring = true).assertDoesNotExist()
    }

    @Test
    fun aLatePushIsSaidAndTheHeaderStaysShortSoTheFirstStoryStartsInTheUpperHalf() {
        rule.setScreen { Screen(sentAt = at.plusSeconds(3_600 + 3 * 3_600 + 50 * 60L)) }
        rule.waitForIdle()
        rule.onNodeWithText("Sent 3h 50m after this range ended.").assertIsDisplayed()
        assertTrue(headerHeight() < 200.dp, "header is ${headerHeight()}")
        val firstTop = rule.onNodeWithText("Qilin hits a hospital network").getUnclippedBoundsInRoot().top
        assertTrue(firstTop < 426.dp, "first story starts at $firstTop")
    }

    @Test
    fun theGuardAtTheBellIsBigEnoughToSeeAndTheCountReadsAsItsValue() {
        rule.setScreen { Screen() }
        rule.waitForIdle()
        val bell = rule.onNodeWithTag("sketch:full", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(bell.bottom - bell.top >= 88.dp, "the bell scene is ${bell.bottom - bell.top}")
        rule.onNodeWithContentDescription("3").assertExists()
    }

    @Test
    @Config(qualifiers = "w832dp-h384dp-land-mdpi")
    fun aShortWindowHasTheCountAndNoBell() {
        rule.setScreen { Screen() }
        rule.waitForIdle()
        assertEquals(0, rule.sketchCount("sketch:full"))
        rule.onNodeWithContentDescription("3").assertExists()
    }

    @Test
    fun theFirstStoryLeadsAndTheRestAreRows() {
        rule.setScreen { Screen() }
        rule.waitForIdle()
        assertEquals(1, rule.onAllNodesWithText(summary, useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test
    fun anOldAlertShowsTheRangeOnly() {
        rule.setScreen { Screen(now = at.plusSeconds(9 * 86_400L)) }
        rule.waitForIdle()
        rule.onNodeWithText("22 Dec, 09:00 to 10:00 UTC").assertIsDisplayed()
        rule.onNodeWithText("ended", substring = true).assertDoesNotExist()
    }

    private fun timed(vararg minutes: Int) = minutes.mapIndexed { i, m -> card("t$i", "Story $i", "Ransomware Activity").copy(readTimeMinutes = m) }

    @Test
    fun aStoryWithNoReadingTimeIsSaid() {
        rule.setScreen { Screen(timed(3, 0, 5)) }
        rule.waitForIdle()
        rule.onNodeWithText("About 8 min for 2 of 3 stories; the rest have no reading time").assertIsDisplayed()
    }

    @Test
    fun aWindowPastTheCapCountsReadingForTheStoriesShown() {
        rule.setScreen { Screen(List(200) { card("m$it", "Story $it", "Ransomware Activity") }, matched = 250) }
        rule.waitForIdle()
        rule.onNodeWithText("Showing 200 of 250").assertIsDisplayed()
        rule.onNodeWithText("About 10 h for the 200 stories shown").assertIsDisplayed()
    }

    @Test
    fun aStoryWithNoReadingTimeIsSaidWhenOnlySomeAreShownToo() {
        val cards = List(200) { card("m$it", "Story $it", "Ransomware Activity").copy(readTimeMinutes = if (it < 20) 0 else 3) }
        rule.setScreen { Screen(cards, matched = 250) }
        rule.waitForIdle()
        rule.onNodeWithText("About 9 h for 180 of the 200 stories shown; the rest have no reading time").assertIsDisplayed()
    }

    @Test
    fun aWholeHourReadsAsHoursAndOneStoryNeedsNoTotal() {
        var shown by mutableStateOf(timed(30, 30))
        rule.setScreen { Screen(shown) }
        rule.waitForIdle()
        rule.onNodeWithText("About 1 h to read all 2 stories").assertIsDisplayed()
        shown = timed(4)
        rule.waitForIdle()
        rule.onNodeWithText("to read", substring = true).assertDoesNotExist()
        rule.onNodeWithText("new story").assertIsDisplayed()
    }

    @Test
    fun theTitleIsTheSubscriptionsNameAndAlertUntilThen() {
        var title by mutableStateOf<String?>(null)
        rule.setScreen { Screen(title = title) }
        rule.waitForIdle()
        rule.onNode(hasText("Alert") and heading).assertIsDisplayed()
        title = "Incident alert"
        rule.waitForIdle()
        rule.onNode(hasText("Incident alert") and heading).assertIsDisplayed()
    }

    @Test
    fun theSubscriptionBehindTheAlertIsOneTapAway() {
        var opened = 0
        rule.setScreen { Screen(onOpenSubscription = { opened++ }) }
        rule.waitForIdle()
        rule.onNodeWithText("Open subscription").performClick()
        assertEquals(1, opened)
    }

    @Test
    fun anAlertThatIsGoneOffersTheSubscriptions() {
        var opened = 0
        rule.setScreen { Screen(state = AlertsState.Failed(DataError.NotFound), onOpenSubscriptions = { opened++ }) }
        rule.waitForIdle()
        rule.onNodeWithText("Try again").assertDoesNotExist()
        rule.onNodeWithText("Open subscriptions").performClick()
        assertEquals(1, opened)
    }
}
