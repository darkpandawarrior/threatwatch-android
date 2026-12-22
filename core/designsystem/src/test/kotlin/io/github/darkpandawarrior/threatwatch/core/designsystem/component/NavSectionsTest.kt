package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import io.github.darkpandawarrior.threatwatch.core.uitest.Variant
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The bar and the rail with all four sections, as a build with the debug menu has them: the tightest they get. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class NavSectionsTest {
    @get:Rule val rule = createComposeRule()

    private val sections =
        listOf(
            NavSection("Feed", Icons.Filled.Home),
            NavSection("Radar", Icons.Filled.Search),
            NavSection("Subscriptions", Icons.Filled.Notifications),
            NavSection("Debug", Icons.Filled.Settings),
        )

    private fun assertNamesAreWhole(variant: Variant) =
        sections.forEach { section ->
            val laid = mutableListOf<TextLayoutResult>()
            rule.onNodeWithText(section.label, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(laid) }
            val text = laid.single()
            assertEquals(1, text.lineCount, "${section.label} is broken in $variant")
            // Not hasVisualOverflow: it compares with the width the text was offered, not with what was drawn.
            assertEquals(section.label.length, text.getLineEnd(0, visibleEnd = true), "${section.label} loses its end in $variant")
            val drawn = text.getLineRight(0) - text.getLineLeft(0)
            assertTrue(!text.isLineEllipsized(0) && drawn <= text.size.width + 1, "${section.label} is cut in $variant: $drawn in ${text.size}")
        }

    @Test
    fun `each section's name stays on one line in the bar`() {
        val host = rule.setScreen { SectionsBar(sections, isSelected = { it == 2 }, onSelect = {}) }
        Variant.entries.forEach {
            host.variant = it
            rule.waitForIdle()
            assertNamesAreWhole(it)
        }
        rule.captureVariants(host, "nav_bar")
    }

    @Test
    @Config(qualifiers = "w832dp-h384dp-land-mdpi")
    fun `the rail keeps room beside each name and stays narrow`() {
        val host = rule.setScreen { SectionsRail(sections, isSelected = { it == 2 }, onSelect = {}, modifier = Modifier.testTag("rail")) }
        Variant.entries.forEach { variant ->
            host.variant = variant
            rule.waitForIdle()
            assertNamesAreWhole(variant)
            val rail = rule.onNodeWithTag("rail").getUnclippedBoundsInRoot()
            assertTrue(rail.width <= 112.dp, "the rail is ${rail.width} wide in $variant")
            val name = rule.onNodeWithText("Subscriptions", useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue(name.left - rail.left >= 4.dp && rail.right - name.right >= 4.dp, "no room beside the name in $variant: $name in $rail")
        }
        rule.captureVariants(host, "nav_rail")
    }
}
