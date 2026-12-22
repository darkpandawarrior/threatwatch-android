package io.github.darkpandawarrior.threatwatch.core.uitest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ActiveFilter
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ActiveFilterRow
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ChipOption
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.CollapsibleSection
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.FilterButton
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.FilterSheetContent
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.FilterSheetScaffold
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionIndexBar
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.TagChip
import io.github.darkpandawarrior.threatwatch.core.designsystem.testing.TestTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class FilterComponentsTest {
    @get:Rule val rule = createComposeRule()

    private fun isHeading() = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    private fun state(value: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, value)

    @Test
    fun theWholeHeaderTogglesAndSaysWhetherItIsOpen() {
        var expanded by mutableStateOf(false)
        rule.setScreen {
            CollapsibleSection("Indicators", expanded, { expanded = it }, count = 4, summary = "CVEs and tools") {
                Text("CVE-2026-0001")
            }
        }
        val header = rule.onNode(hasClickAction())
        header.assert(isHeading()).assert(state("Collapsed")).assertHeightIsAtLeast(48.dp)
        rule.onNodeWithText("CVEs and tools").assertIsDisplayed()
        rule.onNodeWithText("CVE-2026-0001").assertDoesNotExist()

        header.performClick()
        header.assert(state("Expanded"))
        rule.onNodeWithText("CVE-2026-0001").assertIsDisplayed()
        rule.onNodeWithText("CVEs and tools").assertDoesNotExist()

        header.performClick()
        rule.onNodeWithText("CVE-2026-0001").assertDoesNotExist()
    }

    /** Taps the header shut with the clock held: is the content still composed 6 frames (about 100 ms) later? */
    private fun contentLingersAfterCollapse(reduced: Boolean): Boolean {
        var expanded by mutableStateOf(true)
        rule.setContent {
            TestTheme(reduced = reduced) {
                CollapsibleSection("Indicators", expanded, { expanded = it }) { Text("CVE-2026-0001") }
            }
        }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.onNode(hasClickAction()).performClick()
        // Frame by frame with a sync in between, so each recomposition is applied before the next frame.
        repeat(6) {
            rule.mainClock.advanceTimeByFrame()
            rule.waitForIdle()
        }
        return rule.onAllNodes(hasText("CVE-2026-0001")).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun collapsingAnimates() = assertEquals(true, contentLingersAfterCollapse(reduced = false))

    @Test
    fun collapsingIsImmediateUnderReducedMotion() = assertEquals(false, contentLingersAfterCollapse(reduced = true))

    @Test
    fun theIndexBarJumpsAndKeepsTheCurrentSectionInView() {
        val sections = (1..12).map { ChipOption("s$it", "Section number $it") }
        var current by mutableStateOf("s1")
        var jumped: String? = null
        rule.setScreen { SectionIndexBar(sections, current, { jumped = it }) }
        rule.onNodeWithText("Section number 2").performClick()
        assertEquals("s2", jumped)
        rule.onNodeWithText("Section number 12").assertIsNotDisplayed()

        current = "s12"
        rule.waitForIdle()
        rule.onNodeWithText("Section number 12").assertIsDisplayed().assertIsSelected().assertTouchHeightIsEqualTo(48.dp)
    }

    @Test
    fun theFilterButtonSpeaksItsCount() {
        var count by mutableStateOf(0)
        var opened = 0
        rule.setScreen { FilterButton(count, { opened++ }) }
        rule.onNodeWithContentDescription("Filters").assertTouchHeightIsEqualTo(48.dp).performClick()
        assertEquals(1, opened)
        count = 3
        rule.onNodeWithContentDescription("Filters, 3 active").assertIsDisplayed()
        // The badge digit is not read a second time.
        rule.onNodeWithText("3").assertDoesNotExist()
    }

    @Test
    fun aChipRemovesItsOwnFilterAndAnEmptyRowIsGone() {
        var filters by mutableStateOf(listOf(ActiveFilter("tlp:red", "TLP Red"), ActiveFilter("day", "Last 24 hours")))
        rule.setScreen { ActiveFilterRow(filters, { removed -> filters = filters - removed }) }
        rule.onNodeWithContentDescription("Remove filter TLP Red").assertTouchHeightIsEqualTo(48.dp).performClick()
        rule.onNodeWithContentDescription("Remove filter TLP Red").assertDoesNotExist()
        rule.onNodeWithContentDescription("Remove filter Last 24 hours").performClick()
        rule.waitForIdle()
        assertEquals(emptyList(), filters)
    }

    @Test
    fun theSheetFooterStaysReachableUnderALongBodyAtLargeFont() {
        var cleared = 0
        var applied = 0
        var enabled by mutableStateOf(true)
        val host =
            rule.setScreen {
                FilterSheetContent("Filter stories", { cleared++ }, { applied++ }, applyLabel = "Show 12 stories", clearEnabled = enabled) {
                    repeat(60) { Text("Option $it") }
                }
            }
        host.variant = Variant.DarkLarge
        rule.onNodeWithText("Filter stories").assert(isHeading())
        rule.onNodeWithText("Clear all").assertIsDisplayed().performClick()
        rule.onNodeWithText("Show 12 stories").assertIsDisplayed().performClick()
        assertEquals(1 to 1, cleared to applied)
        enabled = false
        rule.onNodeWithText("Clear all").assertIsNotEnabled()
    }

    @Test
    fun theSheetOpensWithItsBodyAndApplyButton() {
        rule.setScreen {
            FilterSheetScaffold("Filter stories", onDismiss = {}, onClearAll = {}, onApply = {}) { Text("Ransomware only") }
        }
        rule.onNodeWithText("Filter stories").assertIsDisplayed()
        rule.onNodeWithText("Ransomware only").assertIsDisplayed()
        rule.onNodeWithText("Apply").assertIsDisplayed()
    }

    @Test
    fun collapsibleSectionsTheIndexAndTheActiveFilters() {
        val host =
            rule.setScreen {
                Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.padding(horizontal = 16.dp)) { FilterButton(3, {}) }
                    ActiveFilterRow(listOf(ActiveFilter("r", "Ransomware only"), ActiveFilter("d", "Last 24 hours"), ActiveFilter("t", "TLP Red")), {})
                    SectionIndexBar(listOf(ChipOption("t", "Today"), ChipOption("y", "Yesterday"), ChipOption("w", "Earlier this week")), "y", {})
                    CollapsibleSection("Today", true, {}, count = 12) {
                        Text("Qilin affiliates pivot to ESXi", Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    }
                    CollapsibleSection("Indicators of compromise", false, {}, count = 4, summary = "CVE-2026-0001, Cobalt Strike, T1486") {
                        TagChip("hidden")
                    }
                }
            }
        rule.captureVariants(host, "filter_components")
    }

    @Test
    fun theFilterSheetBody() {
        val host =
            rule.setScreen {
                FilterSheetContent("Filter stories", {}, {}, applyLabel = "Show 12 stories") {
                    CollapsibleSection("Severity", true, {}, count = 1) {
                        TagChip("TLP Red", Modifier.padding(horizontal = 16.dp), selected = true, onClick = {})
                    }
                    CollapsibleSection("Published", false, {}, summary = "Any time") {}
                }
            }
        rule.captureVariants(host, "filter_sheet")
    }
}
