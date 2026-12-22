package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.DataException
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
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
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class SubscriptionsScreenTest {
    @get:Rule val rule = createComposeRule()

    private val now = Instant.parse("2026-12-22T09:00:00Z")
    private val subs = seededSubscriptions()

    @Composable
    private fun Screen(
        items: LazyPagingItems<Subscription>,
        pauseStates: Map<String, PauseUiState> = emptyMap(),
        snackbar: SnackbarHostState = remember { SnackbarHostState() },
        onPausedChange: (String, Boolean) -> Unit = { _, _ -> },
        onDelete: (String) -> Unit = {},
        onCreate: () -> Unit = {},
        categoryLabels: Map<String, String> = SECTION_NAMES + ("ransomware" to "Ransomware Activity"),
    ) = SubscriptionsScreen(
        items = items,
        pauseStates = pauseStates,
        shakes = emptyMap(),
        now = now,
        snackbar = snackbar,
        onOpen = {},
        onCreate = onCreate,
        onPausedChange = onPausedChange,
        onDelete = onDelete,
        categoryLabels = categoryLabels,
        lastCheckAt = now.minusSeconds(12),
    )

    @Test
    fun aListWithRowsShowsOneSleepingGuardAndTheCreateButton() {
        val host = rule.setScreen { Screen(pagingItemsOf(subs)) }
        rule.waitForIdle()
        rule.onNodeWithText("Incident alert").assertIsDisplayed()
        assertEquals(1, rule.sketchCount("sketch:full"), "one guard, asleep on the paused card")
        rule.onNodeWithContentDescription("Create subscription").assertIsDisplayed()
        assertEquals(0, rule.sketchCount("sketch:mini"))
        rule.assertSketchBudget()
        rule.captureVariants(host, "subs_content")
    }

    @Test
    fun pausedRowsSayPausedInWords() {
        val allPaused = subs.map { it.copy(isPaused = true) }
        val host = rule.setScreen { Screen(pagingItemsOf(allPaused)) }
        rule.waitForIdle()
        rule.onAllNodes(hasText(", Paused", substring = true), useUnmergedTree = true).assertCountEquals(3)
        rule.assertSketchBudget()
        rule.captureVariants(host, "subs_paused")
    }

    @Test
    fun theEmptyStateHasTheSubscribeSketchAndACreateButton() {
        var created = 0
        val host = rule.setScreen { Screen(pagingItemsOf(emptyList()), onCreate = { created++ }) }
        rule.waitForIdle()
        rule.onNodeWithText("No subscriptions yet").assertIsDisplayed()
        assertEquals(1, rule.sketchCount("sketch:full"))
        rule.assertSketchBudget()
        rule.onNodeWithText("Create subscription").assertIsDisplayed()
        rule.onNodeWithContentDescription("Create subscription").assertDoesNotExist()
        rule.captureVariants(host, "subs_empty")
    }

    @Test
    fun aFailedLoadShowsTheWireFixerWithRetry() {
        val host = rule.setScreen { Screen(pagingItemsOf(emptyList(), refresh = LoadState.Error(IllegalStateException("x")))) }
        rule.waitForIdle()
        rule.onNodeWithText("Try again").assertIsDisplayed()
        assertEquals(1, rule.sketchCount("sketch:full"))
        rule.assertSketchBudget()
        rule.captureVariants(host, "subs_error")
    }

    @Test
    fun noNetworkIsTheOfflineErrorWithoutASecondScene() {
        rule.setScreen { Screen(pagingItemsOf(emptyList(), refresh = LoadState.Error(DataException(DataError.Network.NoConnection)))) }
        rule.waitForIdle()
        rule.onNodeWithText("You are offline").assertIsDisplayed()
        rule.assertSketchBudget()
    }

    @Test
    fun togglingTheSwitchReportsTheNewPausedStateAndShowsOneTransientMini() {
        val calls = mutableListOf<Pair<String, Boolean>>()
        rule.setScreen { Screen(pagingItemsOf(subs), onPausedChange = { id, paused -> calls += id to paused }) }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Alerts for Incident alert").performClick()
        rule.waitForIdle()
        assertEquals(listOf("a" to true), calls)
        assertEquals(1, rule.sketchCount("sketch:full"), "the guard moves to the toggled row")
        assertEquals(0, rule.sketchCount("sketch:mini"))
        rule.assertSketchBudget()
    }

    @Test
    fun theDeleteSnackbarCarriesTheSweepMiniAndAnUndoButton() {
        val host = SnackbarHostState()
        var result: SnackbarResult? = null
        rule.setScreen {
            Screen(pagingItemsOf(subs), snackbar = host)
            LaunchedEffect(Unit) { result = host.showSnackbar(DeleteVisuals("Deleted Qilin watch", "Undo")) }
        }
        rule.waitForIdle()
        rule.onNodeWithText("Deleted Qilin watch").assertIsDisplayed()
        rule.onNodeWithText("Undo").assertIsDisplayed()
        assertEquals(1, rule.sketchCount("sketch:mini"))
        rule.assertSketchBudget()
        rule.onNodeWithText("Undo").performClick()
        rule.waitForIdle()
        assertEquals(SnackbarResult.ActionPerformed, result)
    }

    @Test
    fun eachRowSaysWhatItWatchesAndWhenItSendsWithItsZone() {
        val weekly =
            subscription(
                "w",
                "Weekly one",
                cadence = Cadence.Weekly(LocalTime.of(9, 0), DayOfWeek.MONDAY),
                timezone = ZoneId.of("Asia/Kolkata"),
                nextFireAt = now.plusSeconds(3 * 3_600L),
                filters =
                    SubscriptionFilters()
                        .with(FilterField.TargetCountries, listOf("India"))
                        .with(FilterField.Categories, listOf("ransomware"))
                        .with(FilterField.TargetSectors, listOf("Healthcare", "Finance", "Energy")),
            )
        // The server can hold a time for a realtime one; it is still never "due".
        val live = subscription("r", "Live one", nextFireAt = now.minusSeconds(60))
        rule.setScreen { Screen(pagingItemsOf(listOf(weekly, live))) }
        rule.waitForIdle()
        rule.onNodeWithText("Ransomware Activity, Healthcare, Finance +2").assertIsDisplayed()
        rule.onNodeWithText("Weekly, Mondays 09:00, Asia/Kolkata, in 3h").assertIsDisplayed()
        rule.onNodeWithText("As stories publish").assertIsDisplayed()
        rule.onNodeWithText("Due now", substring = true).assertDoesNotExist()
    }

    @Test
    fun aRowNamesItsSectionsWholeAndCountsTheRest() {
        val host = rule.setScreen { Screen(pagingItemsOf(subs)) }
        rule.waitForIdle()

        rule.assertNeverCut(host, "General Threat Activity, Geopolitical / Nation-State Watch, Incidents and Breaches +4")
    }

    @Test
    fun aCategoryWithNoKnownNameShowsItsId() {
        rule.setScreen { Screen(pagingItemsOf(listOf(subscription("a", "Qilin watch"))), categoryLabels = emptyMap()) }
        rule.waitForIdle()
        rule.onNodeWithText("ransomware").assertIsDisplayed()
    }
}
