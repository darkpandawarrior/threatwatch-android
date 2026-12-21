package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.paging.LoadState
import io.github.darkpandawarrior.threatwatch.core.model.CadenceKind
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionDraft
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
    ) = SubscriptionDetailScreen(
        state = state,
        pause = null,
        now = now,
        matches = pagingItemsOf(matches, refresh),
        onBack = {},
        onEdit = {},
        onPausedChange = {},
        onRetry = {},
        onRetryMatches = {},
        onOpenStory = {},
        categoryLabels = mapOf("ransomware" to "Ransomware Activity"),
    )

    private val sub = subscription("s1", "Qilin watch")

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
    fun matchesAreListedWhenPresent() {
        val cards = listOf(StoryCard("k1", "Qilin hits a hospital network", "Glance", now.minusSeconds(3_600), "Ransomware", 4))
        val host = rule.setScreen { Detail(DetailState.Content(sub, MatchesLoad.Loaded), cards) }
        rule.waitForIdle()
        rule.onNodeWithText("Qilin hits a hospital network").assertIsDisplayed()
        rule.captureVariants(host, "subdetail_content")
    }
}
