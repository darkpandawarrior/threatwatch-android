package io.github.darkpandawarrior.threatwatch.core.uitest

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ChipOption
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.PivotChip
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionChipRow
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StoryCard
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.PartialErrorBanner
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class PivotAndStoryCardTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun aPivotChipIsAButtonThatSaysWhatItOpens() {
        var opened = 0
        rule.setScreen { PivotChip("Akira", { opened++ }) }

        rule.onNodeWithText("Akira")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(SemanticsMatcher("says what it opens") { it.config[SemanticsActions.OnClick].label == "Show stories about Akira" })
            .assertTouchHeightIsEqualTo(48.dp)
            .performClick()

        assertEquals(1, opened)
    }

    @Test
    fun aLongNameTakesTwoLinesAndStaysInsideItsSpace() {
        val name = "Microsoft Exchange Server Management Interface"
        val host = rule.setScreen { PivotChip(name, {}, Modifier.widthIn(max = 200.dp)) }
        host.variant = Variant.DarkLarge
        rule.waitForIdle()

        val chip = rule.onNodeWithText(name).getUnclippedBoundsInRoot()
        assertTrue(chip.width <= 200.dp, "width ${chip.width}")
        // Two lines of the label at twice the size.
        assertTrue(chip.height >= 64.dp, "height ${chip.height}")
    }

    @Test
    fun aSectionChipGrowsWithLargeTextInsteadOfClippingIt() {
        val host = rule.setScreen { SectionChipRow(listOf(ChipOption("a", "Ransomware")), "a", {}) }
        host.variant = Variant.DarkLarge
        rule.waitForIdle()

        val text = rule.onNodeWithText("Ransomware", useUnmergedTree = true).getUnclippedBoundsInRoot()
        // A fixed 36dp chip would cap the line there; large text is scaled a little under double.
        assertTrue(text.height > 36.dp, "height ${text.height}")
    }

    private fun layoutOf(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    @Test
    fun onlyIdentifiersAreMonospaced() {
        rule.setScreen {
            Column {
                PivotChip("Qilin", {})
                PivotChip("CVE-2026-0001", {}, monospace = true)
            }
        }

        assertNotEquals(FontFamily.Monospace, layoutOf("Qilin").layoutInput.style.fontFamily)
        assertEquals(FontFamily.Monospace, layoutOf("CVE-2026-0001").layoutInput.style.fontFamily)
    }

    @Test
    fun aCardNeverCutsItsSectionName() {
        // The longest of the seeded section names, in a card as wide as the list makes it.
        val section = "Geopolitical / Nation-State Watch"
        val host =
            rule.setScreen {
                StoryCard("k", "A headline", "At a glance", section, "2h ago", 3, {}, Modifier.padding(horizontal = 16.dp))
            }

        Variant.entries.forEach { variant ->
            host.variant = variant
            rule.waitForIdle()
            val name = layoutOf(section)
            assertFalse((0 until name.lineCount).any(name::isLineEllipsized), "ellipsis in $variant")
            assertEquals(section.length, name.getLineEnd(name.lineCount - 1, visibleEnd = true), "cut in $variant")
        }
        rule.captureVariants(host, "story_card_long_section")
    }

    @Test
    fun aCardCanLeaveOutItsSection() {
        rule.setScreen { StoryCard("k", "Title", "At a glance", "Ransomware Activity", "2h ago", 3, {}, showSection = false) }

        rule.onNodeWithText("Ransomware Activity", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithText("2h ago", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun theRetryButtonDropsUnderTheMessageAtLargeFont() {
        val message = "Could not load the rest of the matching stories."
        val host = rule.setScreen { PartialErrorBanner(message, {}) }

        fun top(text: String) = rule.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot().top
        fun bottom() = rule.onNodeWithText(message).getUnclippedBoundsInRoot().bottom

        assertTrue(top("Try again") < bottom(), "beside the message at normal size")
        host.variant = Variant.DarkLarge
        rule.waitForIdle()
        assertTrue(top("Try again") >= bottom(), "under the message at twice the size")
    }
}
