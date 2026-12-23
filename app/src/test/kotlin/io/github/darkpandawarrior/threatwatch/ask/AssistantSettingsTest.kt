package io.github.darkpandawarrior.threatwatch.ask

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.darkpandawarrior.threatwatch.core.domain.ask.ModelState
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AssistantSettingsTest {
    @get:Rule val rule = createComposeRule()

    private var downloads = 0

    private fun show(
        model: ModelState,
        functionsSupported: Boolean = true,
    ) = rule.setContent {
        Column {
            AssistantSettings(model, functionsSupported, functionsOn = false, onDownload = { downloads++ }, onFunctions = {})
        }
    }

    @Test
    fun theModelIsOnlyFetchedAfterTheReaderAgrees() {
        show(ModelState.Downloadable)

        rule.onNodeWithText("Download the model").performClick()
        rule.onNodeWithText("Not now").performClick()
        assertEquals(0, downloads)

        rule.onNodeWithText("Download the model").performClick()
        rule.onNodeWithText("Download").performClick()
        assertEquals(1, downloads)
    }

    @Test
    fun aPhoneWithoutAModelIsNotOfferedOneAndTheAssistantSwitchIsOff() {
        show(ModelState.Unsupported)

        rule.onNodeWithText("Download the model").assertDoesNotExist()
        rule.onNode(isToggleable()).assertIsOff()
    }

    @Test
    fun whereAndroidHasNoAppFunctionsThereIsNoSwitch() {
        show(ModelState.Unsupported, functionsSupported = false)

        rule.onNode(isToggleable()).assertDoesNotExist()
    }
}
