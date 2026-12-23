package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.ui.test.assertIsNotEnabled
import kotlin.test.assertTrue
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import io.github.darkpandawarrior.threatwatch.core.model.CadenceKind
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.designsystem.testing.TestTheme
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThemeMode
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionDraft
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.testing.subscription
import io.github.darkpandawarrior.threatwatch.core.uitest.assertSketchBudget
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.pagingItemsOf
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import io.github.darkpandawarrior.threatwatch.core.uitest.sketchCount
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class EditorAndDetailScreenTest {
    @get:Rule val rule = createComposeRule()

    private val now = Instant.parse("2026-12-22T09:00:00Z")
    private val noActions = CadenceActions({}, {}, {}, {}, {}, {})

    private fun draft(kind: CadenceKind) = SubscriptionDraft(name = "x", cadenceKind = kind, time = LocalTime.of(9, 0), minute = 15, dayOfMonth = 14)

    @Test
    fun cadenceFieldsAppearAndDisappearWithTheKind() {
        var kind by mutableStateOf(CadenceKind.Realtime)
        rule.setScreen { CadenceEditor(draft(kind), noActions) }
        rule.waitForIdle()
        rule.onNodeWithText("Realtime sends as soon", substring = true).assertIsDisplayed()

        kind = CadenceKind.Hourly
        rule.waitForIdle()
        rule.onNodeWithText("Minute past the hour", substring = true).assertIsDisplayed()

        kind = CadenceKind.Monthly
        rule.waitForIdle()
        rule.onNodeWithText("Day of the month").assertIsDisplayed()
        assertEquals(0, rule.onAllNodes(hasText("Minute past the hour", substring = true)).fetchSemanticsNodes().size)
    }

    @Test
    fun tappingAKindReportsIt() {
        val picked = mutableListOf<CadenceKind>()
        rule.setScreen { CadenceEditor(draft(CadenceKind.Realtime), CadenceActions({ picked += it }, {}, {}, {}, {}, {})) }
        rule.waitForIdle()
        rule.onNodeWithText("Weekly").performClick()
        assertEquals(listOf(CadenceKind.Weekly), picked)
    }

    @Composable
    private fun Detail(
        state: DetailState,
        matches: List<StoryCard> = emptyList(),
        refresh: LoadState = LoadState.NotLoading(true),
        matchCount: Int? = null,
        onEdit: () -> Unit = {},
        onOpenFiltered: (FeedFilters) -> Unit = {},
        onOpenSubscriptions: () -> Unit = {},
        pause: PauseUiState? = null,
        onPausedChange: (Boolean) -> Unit = {},
        activity: MatchActivity? = null,
        onExport: (() -> Unit)? = null,
        deletion: Deletion = Deletion.Idle,
        onDelete: () -> Unit = {},
    ) = SubscriptionDetailScreen(
        state = state,
        pause = pause,
        now = now,
        matches = pagingItemsOf(matches, refresh),
        onBack = {},
        onEdit = onEdit,
        onPausedChange = onPausedChange,
        onRetry = {},
        onRetryMatches = {},
        onOpenStory = {},
        categoryLabels = SECTION_NAMES + ("ransomware" to "Ransomware Activity"),
        matchCount = matchCount,
        onOpenFiltered = onOpenFiltered,
        onOpenSubscriptions = onOpenSubscriptions,
        activity = activity,
        onExport = onExport,
        deletion = deletion,
        onDelete = onDelete,
    )

    private val sub = subscription("s1", "Qilin watch")

    @Test
    fun theBinAsksBeforeItDeletes() {
        var deletes = 0
        var deletion by mutableStateOf<Deletion>(Deletion.Idle)
        rule.setScreen { Detail(DetailState.Content(sub, MatchesLoad.Empty), deletion = deletion, onDelete = { deletes++ }) }
        rule.onNodeWithContentDescription("Delete watch").performClick()
        rule.onNodeWithText("Delete Qilin watch?").assertIsDisplayed()
        assertEquals(0, deletes)

        rule.onNodeWithText("Delete").performClick()
        assertEquals(1, deletes)
        deletion = Deletion.Running
        rule.onNodeWithText("Deleting").assertIsNotEnabled()
        rule.onNodeWithText("Keep").assertIsNotEnabled()

        deletion = Deletion.Failed(DataError.Network.Timeout)
        rule.onNodeWithText("It was not deleted.", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Keep").performClick()
        rule.onNodeWithText("Delete Qilin watch?").assertDoesNotExist()
        assertEquals(1, deletes)
    }

    @Test
    fun aSubscriptionWithNoMatchesShowsTheAllClearSketch() {
        val host = rule.setScreen { Detail(DetailState.Content(sub, MatchesLoad.Empty)) }
        rule.waitForIdle()
        assertEquals(1, rule.sketchCount("sketch:full"))
        rule.assertSketchBudget()
        rule.captureVariants(host, "subdetail_no_matches")
    }

    @Test
    fun categoryIdsShowAsTheirSectionNames() {
        rule.setScreen { Detail(DetailState.Content(sub, MatchesLoad.Empty)) }
        rule.waitForIdle()
        rule.onNodeWithText("Ransomware Activity").assertIsDisplayed()
    }

    @Test
    fun aFilterGroupStartsClosedOpensOnTapAndStaysOpenAcrossRecreation() {
        val restore = StateRestorationTester(rule)
        val wide = sub.copy(filters = sub.filters.with(FilterField.Actors, listOf("Qilin", "Akira", "Clop", "Play")))
        // The test theme turns motion off, so the looping sketch cannot keep the clock busy.
        restore.setContent { TestTheme(ThemeMode.Dark, 1f) { Detail(DetailState.Content(wide, MatchesLoad.Empty)) } }
        val group = rule.onNodeWithText("Actors")
        group.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
        rule.onNodeWithText("Qilin, Akira, Clop and 1 more").assertIsDisplayed()
        rule.onNodeWithText("Play").assertDoesNotExist()
        group.performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Play").assertIsDisplayed()
        restore.emulateSavedInstanceStateRestore()
        rule.waitForIdle()
        group.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded"))
        rule.onNodeWithText("Play").assertIsDisplayed()
    }

    @Test
    fun aMatchesFailureKeepsTheSubscriptionAndOffersItsOwnRetry() {
        val host = rule.setScreen { Detail(DetailState.Content(sub, MatchesLoad.Failed(DataError.Network.Timeout))) }
        rule.waitForIdle()
        rule.onNodeWithText("Qilin watch").assertIsDisplayed()
        rule.onNodeWithText("Try again").assertIsDisplayed()
        rule.assertSketchBudget()
        rule.captureVariants(host, "subdetail_partial_error")
    }

    @Test
    fun aFailedSubscriptionIsTheWholeScreenError() {
        rule.setScreen { Detail(DetailState.Error(DataError.Network.Server(503))) }
        rule.waitForIdle()
        assertEquals(1, rule.sketchCount("sketch:full"))
        rule.assertSketchBudget()
    }

    @Test
    fun theLoadingStateHasNoScenes() {
        rule.setScreen { Detail(DetailState.Loading) }
        rule.waitForIdle()
        assertEquals(0, rule.sketchCount("sketch:full"))
        rule.assertSketchBudget()
    }

    @Test
    fun theChartSaysEveryDayInWordsAndThatTheCountIsPartial() {
        val counts = listOf(1, 0, 2, 3, 0, 1, 4, 2, 0, 5, 3, 1, 2, 4)
        val activity = MatchActivity.Loaded(counts, LocalDate.parse("2026-12-22"), counted = 28, total = 41)
        val cards = listOf(StoryCard("k1", "Qilin hits a hospital network", "Glance", now.minusSeconds(3_600), "Ransomware Activity", 4))
        var exports = 0
        val host = rule.setScreen { Detail(DetailState.Content(sub, MatchesLoad.Loaded), cards, matchCount = 41, activity = activity, onExport = { exports++ }) }
        rule.waitForIdle()

        rule.onNodeWithContentDescription("Matches per day. 9 Dec: 1, 10 Dec: 0", substring = true).assertExists()
        rule.onNodeWithText("28 in all. Most on 18 Dec: 5. Only the newest 28 of 41 were counted, so older days may be low.").assertIsDisplayed()
        rule.captureVariants(host, "subdetail_activity")
        rule.onNodeWithText("Export").performClick()
        assertEquals(1, exports)
    }

    @Test
    fun theChartKeepsItsPlaceWhileItCounts() {
        var activity by mutableStateOf<MatchActivity>(MatchActivity.Loading)
        rule.setScreen { Detail(DetailState.Content(sub, MatchesLoad.Empty), activity = activity) }
        rule.waitForIdle()
        val before = rule.onNodeWithText("Matching stories").getUnclippedBoundsInRoot().top

        activity = MatchActivity.Loaded(List(ACTIVITY_DAYS) { 0 }, LocalDate.parse("2026-12-22"), counted = 0, total = 0)
        rule.waitForIdle()

        rule.onNodeWithText("No matches in these 14 days.").assertIsDisplayed()
        assertEquals(before, rule.onNodeWithText("Matching stories").getUnclippedBoundsInRoot().top)
    }

    @Test
    fun matchesAreListedWhenPresent() {
        val healthcare = seededSubscriptions().last().copy(isPaused = false)
        val cards =
            listOf(
                StoryCard("k1", "Qilin hits a hospital network", "Glance", now.minusSeconds(3_600), "Ransomware Activity", 4),
                StoryCard("k2", "Patient portal breach exposes bookings", "Glance", now.minusSeconds(7_200), "Incidents and Breaches", 3),
            )
        // A preview page: the server counts more than are listed.
        val host = rule.setScreen { Detail(DetailState.Content(healthcare, MatchesLoad.Loaded), cards, matchCount = 14) }
        rule.waitForIdle()
        rule.onNodeWithText("Categories").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("14").assertIsDisplayed()
        rule.onNodeWithText("Qilin hits a hospital network").assertIsDisplayed()
        rule.captureVariants(host, "subdetail_content")
    }

    @Test
    fun theMatchCountIsTheServersNotTheRowsLoaded() {
        val cards = List(2) { StoryCard("k$it", "Story $it", "Glance", now, "Ransomware", 4) }
        var count by mutableStateOf<Int?>(null)
        rule.setScreen { Detail(DetailState.Content(sub, MatchesLoad.Loaded), cards, matchCount = count) }
        rule.waitForIdle()
        // Two rows are loaded; their number is not the count.
        rule.onNodeWithText("2").assertDoesNotExist()
        count = 37
        rule.waitForIdle()
        rule.onNodeWithText("37").assertIsDisplayed()
    }

    @Test
    fun aFilterValueOpensItsStoriesCategoriesByKey() {
        val opened = mutableListOf<FeedFilters>()
        val watching = sub.copy(filters = sub.filters.with(FilterField.Actors, listOf("Qilin")))
        rule.setScreen { Detail(DetailState.Content(watching, MatchesLoad.Empty), onOpenFiltered = { opened += it }) }
        rule.waitForIdle()
        rule.onNodeWithText("Categories").performClick()
        rule.onNodeWithText("Actors").performClick()
        rule.waitForIdle()
        // The group's summary says the same word, so ask for the chip: it speaks what a tap does.
        rule.onNode(hasClickLabel("Show stories about Ransomware Activity")).performClick()
        rule.onNode(hasClickLabel("Show stories about Qilin")).performClick()
        assertEquals(
            listOf(
                FeedFilters(entities = SubscriptionFilters().with(FilterField.Categories, listOf("ransomware"))),
                FeedFilters(entities = SubscriptionFilters().with(FilterField.Actors, listOf("Qilin"))),
            ),
            opened,
        )
    }

    @Test
    fun aRejectedPauseSaysSoHereAndCanBeAskedAgain() {
        val asked = mutableListOf<Boolean>()
        var pause by mutableStateOf(PauseUiState(desired = false, confirmed = false, syncing = false, lastError = DataError.Network.Timeout))
        rule.setScreen { Detail(DetailState.Content(sub, MatchesLoad.Empty), pause = pause, onPausedChange = { asked += it }) }
        rule.waitForIdle()

        rule.onNodeWithText("Couldn't pause Qilin watch").assertIsDisplayed()
        rule.onNodeWithText("Try again").performClick()
        assertEquals(listOf(true), asked)

        pause = PauseUiState(desired = true, confirmed = true, syncing = false, lastError = DataError.Network.Timeout)
        rule.waitForIdle()
        rule.onNodeWithText("Couldn't resume Qilin watch").assertIsDisplayed()

        pause = PauseUiState(desired = false, confirmed = true, syncing = true)
        rule.waitForIdle()
        rule.onNodeWithText("Couldn't", substring = true).assertDoesNotExist()
    }

    /** The same row as in the feed and behind an alert: section and age first, then the headline. */
    @Test
    fun aMatchIsDrawnAsAStoryRow() {
        val story = StoryCard("k", "A headline", "Glance", now.minusSeconds(3_600), "Incidents and Breaches", 4)
        rule.setScreen { Detail(DetailState.Content(sub, MatchesLoad.Loaded), listOf(story)) }
        rule.waitForIdle()

        val section = rule.onNodeWithText("Incidents and Breaches", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val title = rule.onNodeWithText("A headline", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(section.top < title.top, "the section line is above the headline")
    }

    @Test
    fun theSwitchSaysActiveBesideItWhenOn() {
        var pause by mutableStateOf<PauseUiState?>(null)
        rule.setScreen { Detail(DetailState.Content(sub, MatchesLoad.Empty), pause = pause) }
        rule.waitForIdle()
        rule.onNodeWithText("Active").assertIsDisplayed()

        pause = PauseUiState(desired = true, confirmed = true, syncing = false)
        rule.waitForIdle()
        rule.onNodeWithText("Active").assertDoesNotExist()
        rule.onNodeWithText("Paused").assertIsDisplayed()
    }

    private fun hasClickLabel(label: String) =
        SemanticsMatcher("click label is $label") { it.config.getOrNull(SemanticsActions.OnClick)?.label == label }

    @Test
    fun noMatchesOffersToEditTheFilters() {
        var edits = 0
        rule.setScreen { Detail(DetailState.Content(sub, MatchesLoad.Empty), onEdit = { edits++ }) }
        rule.waitForIdle()
        rule.onNodeWithText("Edit filters").performScrollTo().performClick()
        assertEquals(1, edits)
    }

    @Test
    fun aDeletedSubscriptionOffersTheListAndNoRetry() {
        var opened = 0
        rule.setScreen { Detail(DetailState.Error(DataError.NotFound), onOpenSubscriptions = { opened++ }) }
        rule.waitForIdle()
        rule.onNodeWithText("Try again").assertDoesNotExist()
        rule.onNodeWithText("Open watches").performClick()
        assertEquals(1, opened)
    }
}
