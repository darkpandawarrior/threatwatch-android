package io.github.darkpandawarrior.threatwatch.core.uitest

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.AdaptiveListDetail
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.rememberIsExpandedWidth
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AdaptiveListDetailTest {
    @get:Rule val rule = createComposeRule()

    private fun show(onExpanded: (Boolean) -> Unit = {}) =
        rule.setScreen {
            onExpanded(rememberIsExpandedWidth())
            AdaptiveListDetail(
                list = { select ->
                    Column {
                        Text("Feed list")
                        TextButton(onClick = { select("k7") }) { Text("Open k7") }
                    }
                },
                detail = { key, _ -> Text("Story $key") },
                placeholder = { Text("Pick a story") },
            )
        }

    @Test
    @Config(sdk = [35], qualifiers = "w1024dp-h700dp-mdpi")
    fun onAnExpandedWindowTheListAndTheStorySitSideBySide() {
        var expanded = false
        show { expanded = it }
        rule.waitForIdle()
        assertTrue(expanded, "1024dp is expanded")
        rule.onNodeWithText("Feed list").assertIsDisplayed()
        rule.onNodeWithText("Pick a story").assertIsDisplayed()
        rule.onNodeWithText("Open k7").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Story k7").assertIsDisplayed()
        rule.onNodeWithText("Feed list").assertIsDisplayed()
        assertEquals(0, rule.onAllNodesWithText("Pick a story").fetchSemanticsNodes().size, "the placeholder is replaced")
        // Back closes the story and leaves the list (not the screen).
        androidx.test.espresso.Espresso.pressBack()
        rule.waitForIdle()
        rule.onNodeWithText("Feed list").assertIsDisplayed()
        rule.onNodeWithText("Pick a story").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
    fun onAPhoneOnePaneShowsAtATimeAndTheListComesBackWithBack() {
        var expanded = true
        show { expanded = it }
        rule.waitForIdle()
        assertFalse(expanded, "393dp is compact")
        rule.onNodeWithText("Feed list").assertIsDisplayed()
        rule.onNodeWithText("Open k7").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Story k7").assertIsDisplayed()
        assertEquals(0, rule.onAllNodesWithText("Feed list").fetchSemanticsNodes().size, "the list leaves while the story is open")
        androidx.test.espresso.Espresso.pressBack()
        rule.waitForIdle()
        rule.onNodeWithText("Feed list").assertIsDisplayed()
    }
}
