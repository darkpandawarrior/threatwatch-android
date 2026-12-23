package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.darkpandawarrior.threatwatch.core.designsystem.testing.TestTheme
import io.github.darkpandawarrior.threatwatch.core.domain.ask.AskSource
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AskedFeedTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun theNoteSaysWhoReadTheWordsAndWhatItLeftOut() {
        var cleared = 0
        var dismissed = 0
        rule.setContent {
            TestTheme {
                AskedLine("clinic", AskNote(AskSource.Rules, listOf("Atlantis")), onClearText = { cleared++ }, onDismissNote = { dismissed++ })
            }
        }

        rule.onNodeWithText("Filters read by plain rules. Left out: Atlantis.").assertIsDisplayed()
        rule.onNodeWithText("Text: clinic").performClick()
        rule.onNodeWithContentDescription("Hide this note").performClick()

        assertEquals(1, cleared)
        assertEquals(1, dismissed)
    }

    @Test
    fun aPlainSearchCarriesNoNote() {
        rule.setContent { TestTheme { AskedLine("clinic", note = null, onClearText = {}, onDismissNote = {}) } }

        rule.onNodeWithText("Text: clinic").assertIsDisplayed()
        rule.onNodeWithContentDescription("Hide this note").assertDoesNotExist()
    }
}
