package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import kotlin.test.assertNotEquals
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.darkpandawarrior.threatwatch.core.domain.insight.LeftOut
import io.github.darkpandawarrior.threatwatch.core.model.CadenceKind
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.FilterOption
import io.github.darkpandawarrior.threatwatch.core.model.PublishedRange
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.uitest.Variant
import io.github.darkpandawarrior.threatwatch.core.uitest.captureScreen
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class EditorScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val now = Instant.parse("2026-12-22T12:00:00Z")
    private val categories =
        listOf("Ransomware Activity", "Incidents and Breaches", "Notable Vulnerabilities").map { FilterOption(it, it) }
    private val filters = SubscriptionFilters().with(FilterField.RansomwareFamilies, listOf("LockBit"))
    private val draft = EditorDraft(name = "LockBit", filters = mapOf("categories" to listOf("Ransomware Activity"), "ransomware_families" to listOf("LockBit")), kind = "Daily", time = "09:00")
    private val from = Instant.parse("2026-12-15T09:00:00Z")
    private val ready =
        EstimateState.Ready(EstimateLine.Sent(CadenceKind.Daily, checks = 7, alerts = 2, stories = 3, largest = 2), filters, from, now)

    private fun ui(
        dirty: Boolean = false,
        leftOut: List<LeftOut> = emptyList(),
        unlisted: Boolean = false,
        paused: Boolean = false,
        shown: EditorDraft = draft,
    ) = EditorUiState(
        isEdit = false,
        load = EditorLoad.Ready,
        draft = shown,
        errors = emptyMap(),
        saving = false,
        canSave = true,
        isDirty = dirty,
        leftOut = leftOut,
        unlistedName = unlisted,
        isPaused = paused,
    )

    @Composable
    private fun Editor(
        ui: EditorUiState,
        estimate: EstimateState = EstimateState.Hidden,
        onBack: () -> Unit = {},
        onRetryEstimate: () -> Unit = {},
        onOpenFiltered: (FeedFilters) -> Unit = {},
        onOpenSubscriptions: () -> Unit = {},
    ) = SubscriptionEditorScreen(
        ui = ui,
        now = now,
        snackbar = remember { SnackbarHostState() },
        cadence = CadenceActions({}, {}, {}, {}, {}, {}),
        optionsOf = { field -> MutableStateFlow(OptionsState.Ready("", if (field == FilterField.Categories) categories else emptyList())) },
        queryOf = { MutableStateFlow("") },
        onBack = onBack,
        onNameChange = {},
        onTimezoneChange = {},
        onToggleOption = { _, _ -> },
        onRemoveValue = { _, _ -> },
        onQueryChange = { _, _ -> },
        onRetryOptions = {},
        onRetryLoad = {},
        onSave = {},
        estimate = estimate,
        onRetryEstimate = onRetryEstimate,
        onOpenFiltered = onOpenFiltered,
        onOpenSubscriptions = onOpenSubscriptions,
    )

    private fun systemBack() = rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }

    @Test
    fun aSubscriptionThatIsGoneOffersTheListAndNoRetry() {
        var opened = 0
        val gone = ui().copy(isEdit = true, load = EditorLoad.Failed(DataError.NotFound), canSave = false)
        rule.setScreen { Editor(gone, onOpenSubscriptions = { opened++ }) }

        rule.onNodeWithText("This watch is no longer available").assertIsDisplayed()
        rule.onNodeWithText("Try again").assertDoesNotExist()
        rule.onNodeWithText("Save changes").assertDoesNotExist()
        rule.onNodeWithText("Open watches").performClick()
        assertEquals(1, opened)
    }

    @Test
    fun backWithChangesAsksFirstFromTheArrowAndTheSystem() {
        var left = 0
        rule.setScreen { Editor(ui(dirty = true), onBack = { left++ }) }

        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Discard changes?").assertIsDisplayed()
        rule.onNodeWithText("Keep editing").performClick()
        rule.onNodeWithText("Discard changes?").assertDoesNotExist()
        assertEquals(0, left)

        systemBack()
        rule.onNodeWithText("Discard").performClick()
        assertEquals(1, left)
    }

    @Test
    fun aServerErrorOnSaveNamesItsCode() {
        assertTrue("503" in DataError.Network.Server(503).message(rule.activity))
    }

    @Test
    fun backWithoutChangesLeavesAtOnce() {
        var left = 0
        rule.setScreen { Editor(ui(), onBack = { left++ }) }
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Discard changes?").assertDoesNotExist()
        assertEquals(1, left)
    }

    @Test
    fun aFilledInEditorSaysWhatWasLeftOutAndWhatItWouldHaveSent() {
        val opened = mutableListOf<FeedFilters>()
        val host =
            rule.setScreen {
                Editor(ui(leftOut = listOf(LeftOut.Published, LeftOut.Tlp), unlisted = true), ready, onOpenFiltered = { opened += it })
            }
        rule.waitForIdle()
        rule.onNodeWithText("Not part of a watch: dates, TLP.").assertIsDisplayed()
        rule.onNodeWithText("Ransomware Activity").assertIsDisplayed()
        rule.captureVariants(host, "editor_prefilled")
        rule.onNodeWithText("This name is not in the server's list, so it may not be accepted.").performScrollTo().assertIsDisplayed()
        rule
            .onNodeWithText("The last 7 daily checks would have sent 2 alerts with 3 stories, at most 2 in one.")
            .performScrollTo()
            .assertIsDisplayed()
        rule.onNodeWithText("An estimate from publish times. Late stories can change it.").assertExists()
        // Scrolled to in each look: larger text pushes it further down.
        Variant.entries.forEach {
            host.variant = it
            rule.waitForIdle()
            rule.onNodeWithText("See these stories").performScrollTo()
            rule.captureScreen("editor_estimate_${it.suffix}")
        }
        rule.onNodeWithText("See these stories").performScrollTo().performClick()
        assertEquals(listOf(FeedFilters(entities = filters, published = PublishedRange.Between(from, now))), opened)
    }

    @Test
    fun eachEstimateStateReadsAsASentence() {
        var estimate by mutableStateOf<EstimateState>(EstimateState.NoFilter)
        var paused by mutableStateOf(false)
        var retries = 0
        rule.setScreen { Editor(ui(paused = paused), estimate, onRetryEstimate = { retries++ }) }

        fun says(text: String) {
            rule.waitForIdle()
            rule.onNodeWithText(text).performScrollTo().assertIsDisplayed()
        }

        fun showing(line: EstimateLine) {
            estimate = EstimateState.Ready(line, filters, from, now)
        }

        says("Choose a filter to see an estimate.")
        estimate = EstimateState.Loading
        says("Checking past stories")
        estimate = EstimateState.Failed
        says("Could not load an estimate.")
        rule.onNodeWithText("Try again").performScrollTo().performClick()
        assertEquals(1, retries)
        rule.onNodeWithText("Create watch").assertIsEnabled()

        showing(EstimateLine.Realtime(15, Span(7)))
        says("15 stories matched in the last 7 days. Each could arrive as its own alert.")
        showing(EstimateLine.Matched(1, Span(30)))
        says("1 story matched in the last 30 days.")
        showing(EstimateLine.Nothing(Span(4, weeks = true)))
        says("Nothing matched in the last 4 weeks. You may still get alerts later.")
        rule.onNodeWithText("See these stories").assertDoesNotExist()
        showing(EstimateLine.TooMany(Span(7)))
        says("More than 50 stories matched in the last 7 days. Alerts may be frequent.")
        rule.onNodeWithText("No alerts are sent while this is paused.").assertDoesNotExist()
        paused = true
        says("No alerts are sent while this is paused.")
    }

    @Test
    fun aRealtimeSummaryNamesNoTimeAndNoZone() {
        rule.setScreen { Editor(ui(shown = draft.copy(kind = "Realtime", time = null, timezone = "Asia/Kolkata"))) }
        rule.onNodeWithText("As stories publish").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Next run", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Realtime, Asia/Kolkata").assertDoesNotExist()
    }

    @Test
    fun atLargeTextTheScheduleKindsSitTwoToARow() {
        val host = rule.setScreen { CadenceEditor(draft.toDomain(), CadenceActions({}, {}, {}, {}, {}, {})) }

        fun top(kind: String) = rule.onNodeWithText(kind).getUnclippedBoundsInRoot().top

        rule.waitForIdle()
        assertEquals(top("Realtime"), top("Daily"))
        host.variant = Variant.DarkLarge
        rule.waitForIdle()
        assertEquals(top("Realtime"), top("Hourly"))
        assertTrue(top("Daily") > top("Realtime"))
    }

    @Test
    fun `back and the arrow are held while a save is running, so its result cannot be lost`() {
        var left = 0
        rule.setScreen { Editor(ui(dirty = true).copy(saving = true, canSave = false), onBack = { left++ }) }

        rule.onNodeWithContentDescription("Back").performClick()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()

        assertEquals(0, left)
        rule.onNodeWithText("Discard changes?").assertDoesNotExist()
        assertFalse(rule.activity.isFinishing, "the held Back must not fall through to the system")
    }


    /** It is a fact, not something to press, so it is not in the colour of the things that are. */
    @Test
    fun `the next run is not drawn in the link colour`() {
        var link = Color.Unspecified
        var quiet = Color.Unspecified
        rule.setScreen {
            link = MaterialTheme.colorScheme.primary
            quiet = MaterialTheme.colorScheme.onSurfaceVariant
            Editor(ui())
        }
        rule.waitForIdle()

        val laidOut = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText("Next run", substring = true, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(laidOut) }

        assertEquals(quiet, laidOut.single().layoutInput.style.color)
        assertNotEquals(link, laidOut.single().layoutInput.style.color)
    }

}
