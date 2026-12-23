package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.uitest.Variant
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w345dp-h700dp-mdpi")
class AskBarTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun theBarOpensAskAndItsWordsAreNeverCut() {
        var opened = 0
        val host = rule.setScreen { Surface { AskBar(onOpen = { opened++ }) } }
        Variant.entries.forEach { variant ->
            host.variant = variant
            rule.waitForIdle()
            val laid = mutableListOf<TextLayoutResult>()
            rule.onNodeWithText("Search, ask, or jump to a name", useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(laid) }
            assertEquals(false, laid.single().let { it.isLineEllipsized(it.lineCount - 1) }, "cut in $variant")
        }
        rule.onNodeWithTag("ask-bar").assertHasClickAction().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, opened)
        rule.captureVariants(host, "ask_bar")
    }
}
