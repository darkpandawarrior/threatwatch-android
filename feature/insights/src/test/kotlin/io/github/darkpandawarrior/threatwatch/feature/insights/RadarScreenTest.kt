package io.github.darkpandawarrior.threatwatch.feature.insights

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Change
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Comparison
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Coverage
import io.github.darkpandawarrior.threatwatch.core.domain.insight.EntityField
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Standout
import io.github.darkpandawarrior.threatwatch.core.domain.insight.ValueCount
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.uitest.Variant
import io.github.darkpandawarrior.threatwatch.core.uitest.captureScreen
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import io.github.darkpandawarrior.threatwatch.core.uitest.sketchCount
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class RadarScreenTest {
    @get:Rule val rule = createComposeRule()

    private val zone = ZoneId.of("Asia/Kolkata")
    private val loadedNow = sample(quiet("c", 21))
    private val loadedBefore = sample(quiet("p", 18))

    private fun row(
        name: String,
        field: EntityField,
        now: Int,
        before: Int,
        coverage: Coverage = Coverage.Silent,
        alsoNamed: List<Pair<EntityField, String>> = emptyList(),
    ) = RadarRow(
        Standout(field, name, if (before == 0) Change.New else Change.Up, now, before, quiet("r", now), alsoNamed),
        coverage,
    )

    private val paused = subscription("s1", "All", FilterField.Actors, "Akira", paused = true)

    private val threeRows =
        listOf(
            row("T1190", EntityField.Technique, 5, 1, Coverage.Uncovered),
            row("Akira", EntityField.Actor, 3, 0, Coverage.PausedOnly(listOf(paused)), listOf(EntityField.Malware to "Megazord")),
            row("Check Point", EntityField.Vendor, 2, 0),
        )

    private fun state(
        comparison: Comparison? = Comparison.Compared(threeRows.map { it.standout }),
        rows: List<RadarRow> = threeRows,
        window: RadarWindow = RadarWindow.Week,
        current: Half = Half.Loaded(loadedNow),
        previous: Half = Half.Loaded(loadedBefore),
        values: List<ValueCount> = listOf(ValueCount("Akira", 4), ValueCount("Qilin", 2), ValueCount("Scattered Spider", 1)),
    ) = RadarState(
        window = window,
        from = NOW - window.length,
        to = NOW,
        current = current,
        previous = previous,
        comparison = comparison,
        rows = rows,
        values = values,
    )

    private fun show(
        state: RadarState = state(),
        actions: RadarActions = RadarActions(),
    ) = rule.setScreen { RadarScreen(state, zone, actions) }.also { rule.waitForIdle() }

    private fun scrollTo(text: String) = rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText(text))

    private fun assertShown(text: String) {
        scrollTo(text)
        rule.onNodeWithText(text).assertExists()
    }

    /** Screens are shown still in tests. This one moves, in a window that has the focus. */
    private val focused =
        object : WindowInfo {
            override val isWindowFocused = true
        }

    @Composable
    private fun Moving(content: @Composable () -> Unit) =
        CompositionLocalProvider(LocalReducedMotion provides false, LocalWindowInfo provides focused, content = content)

    /** A total on its way up would read "1 stories reported". The number drawn first is the number. */
    @Test
    fun theTotalIsDrawnWholeFromTheFirstFrame() {
        rule.mainClock.autoAdvance = false
        rule.setScreen { Moving { RadarScreen(state(), zone, RadarActions()) } }
        rule.mainClock.advanceTimeByFrame()
        fun drawn() = rule.onNodeWithContentDescription("21 stories").captureToImage().toPixelMap().let { it.buffer.toList() }
        val first = drawn()

        rule.mainClock.advanceTimeBy(3_000)

        assertTrue("the total changed after it was first drawn", first == drawn())
    }

    @Test
    fun theRangeAndBothTotalsArePrinted() {
        show()
        assertShown("15 Dec, 14:00 to 22 Dec, 14:00 IST")
        rule.onNodeWithContentDescription("21 stories").assertExists()
        assertShown("18 stories in the 7 days before")
    }

    @Test
    fun aRowSaysBothNumbersOrThatThereWereNone() {
        show()
        assertShown("Technique T1190: 5 stories, up from 1 in the 7 days before")
        assertShown("None of these 5 stories fits a subscription.")
        assertShown("Akira: 3 stories, none in the 7 days before")
        assertShown("The same stories also name Megazord")
        assertShown("Only \"All\" fits these stories, and it is paused.")
        assertShown("Check Point: 2 stories, none in the 7 days before")
    }

    @Test
    fun theButtonsStartWhereTheTextAboveThemStarts() {
        show()
        fun left(text: String) = rule.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot().left
        scrollTo("Watch")
        assertEquals(left("None of these 5 stories fits a subscription.").value, left("Watch").value, 0.5f)
        scrollTo("Open subscription")
        assertEquals(left("Only \"All\" fits these stories, and it is paused.").value, left("Open subscription").value, 0.5f)
    }

    @Test
    fun theRowsControlsDoWhatTheySay() {
        val asked = mutableListOf<String>()
        show(
            actions =
                RadarActions(
                    onOpenValue = { field, name -> asked += "open $field $name" },
                    onWatch = { field, name -> asked += "watch $field $name" },
                    onOpenSubscription = { asked += "subscription $it" },
                ),
        )
        scrollTo("Technique T1190: 5 stories, up from 1 in the 7 days before")
        rule.onNodeWithText("Technique T1190: 5 stories, up from 1 in the 7 days before").performClick()
        rule.onNodeWithContentDescription("Watch T1190").performClick()
        scrollTo("Open subscription")
        rule.onNodeWithText("Open subscription").performClick()
        scrollTo("Qilin")
        rule.onNodeWithText("Qilin").performClick()
        assertEquals(listOf("open Technique T1190", "watch Technique T1190", "subscription s1", "open Actor Qilin"), asked)
    }

    @Test
    fun aRowIsOneButtonThatSaysWhatItOpensAndIsTallEnough() {
        show()
        val row = "Technique T1190: 5 stories, up from 1 in the 7 days before"
        scrollTo(row)
        rule.onNode(
            hasText(row) and
                SemanticsMatcher("opens its stories") {
                    it.config.getOrNull(SemanticsActions.OnClick)?.label == "Show stories about T1190" &&
                        it.config.getOrNull(SemanticsProperties.Role) == Role.Button
                },
        ).assertHeightIsAtLeast(48.dp)
        rule.onNode(hasContentDescription("Watch T1190")).assertHeightIsAtLeast(40.dp)
    }

    @Test
    fun severalPausedSubscriptionsOpenTheList() {
        var opened = 0
        val both = row("Akira", EntityField.Actor, 2, 0, Coverage.PausedOnly(listOf(paused, paused.copy(id = "s2"))))
        show(state(Comparison.Compared(listOf(both.standout)), listOf(both)), RadarActions(onOpenSubscriptions = { opened++ }))
        assertShown("Only paused subscriptions fit these stories.")
        rule.onNodeWithText("Open subscriptions").performClick()
        assertEquals(1, opened)
    }

    @Test
    fun fiveRowsThenShowAll() {
        val many = (1..7).map { row("Actor $it", EntityField.Actor, 2, 0) }
        var all = 0
        show(state(Comparison.Compared(many.map { it.standout }), many), RadarActions(onShowAllRows = { all++ }))
        assertShown("Actor 5: 2 stories, none in the 7 days before")
        rule.onNodeWithText("Actor 6: 2 stories, none in the 7 days before").assertDoesNotExist()
        scrollTo("Show all")
        rule.onNodeWithText("Show all").performClick()
        assertEquals(1, all)
    }

    @Test
    fun eachReasonForNoRowsIsWorded() {
        var comparison: Comparison? = Comparison.Compared(emptyList())
        var window = RadarWindow.Week
        val tick = mutableStateOf(0)
        rule.setScreen {
            tick.value
            RadarScreen(state(comparison, emptyList(), window), zone, RadarActions())
        }

        fun says(
            next: Comparison,
            text: String,
            span: RadarWindow = RadarWindow.Week,
        ) {
            comparison = next
            window = span
            tick.value++
            rule.waitForIdle()
            assertShown(text)
        }

        says(Comparison.Compared(emptyList()), "Nothing stands out against the 7 days before.")
        says(Comparison.NothingBefore, "There are no stories from the 7 days before, so there is nothing to compare.")
        says(Comparison.TooFewBefore(2), "Only 2 stories in the 24 hours before. Too few to compare.", RadarWindow.Day)
        says(Comparison.TooFewBefore(1), "Only 1 story in the 7 days before. Too few to compare.")
        says(Comparison.TooMany(640), "640 stories in the 30 days before. Too many to compare; choose a shorter one.", RadarWindow.Month)
        says(Comparison.Changed, "The list changed while loading. Refresh to compare.")
    }

    @Test
    fun tooManyInThisWindowSaysSoAndTheNamesAreLabelledAsASample() {
        val newest = sample(quiet("c", 200), serverCount = 640)
        show(state(Comparison.TooMany(640), emptyList(), current = Half.Loaded(newest)))
        assertShown("640 stories in this window. Too many to compare; choose a shorter one.")
        assertShown("Based on the newest 200 of 640.")
    }

    @Test
    fun aFailedEarlierHalfSaysSoAndKeepsTheNames() {
        var retried = 0
        show(state(null, emptyList(), previous = Half.Failed), RadarActions(onRetryPrevious = { retried++ }))
        assertShown("Could not load the earlier stories.")
        rule.onNodeWithText("Retry").performClick()
        assertShown("Scattered Spider")
        assertEquals(1, retried)
    }

    @Test
    fun aFailedCurrentHalfKeepsTheEarlierTotal() {
        show(state(null, emptyList(), current = Half.Failed, values = emptyList()))
        assertShown("Could not load the stories.")
        assertShown("18 stories in the 7 days before")
        rule.onNodeWithText("MOST REPORTED").assertDoesNotExist()
    }

    @Test
    fun content() {
        val host = show()
        rule.captureVariants(host, "radar_content")
    }

    @Test
    @Config(qualifiers = "w393dp-h1400dp-mdpi")
    fun wholeContent() {
        val host = show()
        rule.captureVariants(host, "radar_whole")
    }

    @Test
    fun tooFewToCompare() {
        val two = Half.Loaded(sample(quiet("p", 2)))
        // A day's worth, not the week's totals the other pictures use.
        val day = Half.Loaded(sample(quiet("c", 3)))
        val named = listOf(ValueCount("Akira", 2), ValueCount("Qilin", 1))
        show(state(Comparison.TooFewBefore(2), emptyList(), RadarWindow.Day, current = day, previous = two, values = named))
        rule.captureScreen("radar_too_few_dark")
    }

    private fun count(tag: String) = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().size

    @Test
    fun theTotalCountsToTheNumberOfStoriesBesideASweepingRadarAndTheGuard() {
        show()
        rule.onNodeWithContentDescription("21 stories").assertExists()
        assertEquals(1, count("radar-sweep"))
        assertEquals(1, rule.sketchCount("sketch:mini"))
    }

    @Test
    fun rowsThatAreUpHaveTwoBarsOnOneScaleNewOnesSaySoAndEveryNameHasOne() {
        show()
        assertEquals(3, count("bar-now"))
        // Two of the three had no stories before: an empty bar reads as a fault, so the word stands there.
        assertEquals(1, count("bar-before"))
        assertEquals(2, rule.onAllNodesWithText("new", useUnmergedTree = true).fetchSemanticsNodes().size)
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Scattered Spider"))
        assertTrue(count("bar-named") >= 1)
    }

    @Test
    @Config(qualifiers = "w832dp-h384dp-land-mdpi")
    fun aShortWindowHasTheNumberAndNoRadarOrGuard() {
        show()
        rule.onNodeWithContentDescription("21 stories").assertExists()
        assertEquals(0, count("radar-sweep"))
        assertEquals(0, rule.sketchCount("sketch:mini"))
    }

    @Test
    fun atTwiceTheTextSizeTheGuardGivesWay() {
        show().variant = Variant.DarkLarge
        rule.waitForIdle()
        assertEquals(0, rule.sketchCount("sketch:mini"))
    }

    @Test
    fun loading() {
        show(state(null, emptyList(), current = Half.Loading, previous = Half.Loading, values = emptyList()))
        rule.captureScreen("radar_loading_dark")
    }

    @Test
    fun earlierFailed() {
        show(state(null, emptyList(), previous = Half.Failed))
        rule.captureScreen("radar_earlier_failed_dark")
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun tabletKeepsRowsNarrow() {
        show()
        rule.captureScreen("radar_tablet_dark")
    }

    @Test
    fun helpExplainsTheRadar() {
        rule.setScreen { RadarScreen(RadarState(RadarWindow.Day, Instant.EPOCH, Instant.EPOCH), zone, RadarActions()) }

        rule.onNodeWithContentDescription("Help").performClick()

        rule.onNodeWithText("Only the period before").assertExists()
    }
}
