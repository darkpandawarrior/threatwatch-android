package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.SavedStateHandle
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.FilterOption
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock

/** What the reader is told when a save gets no answer in time: the outcome is not known, and Back works again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class EditorSaveTimeoutTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun `a save with no answer says it may be saved and gives Back again`() {
        val repo = FakeSubscriptionRepository().apply { createResult = { Outcome.Failure(DataError.Network.Timeout) } }
        val vm =
            SubscriptionEditorViewModel(repo, FakeNewsRepository(), SavedStateHandle(), FakeMinuteTicker(), FakeInsightRepository(), Clock.systemUTC())
        rule.setScreen { SubscriptionEditorDestination(onClose = {}, viewModel = vm) }

        rule.runOnUiThread {
            vm.onNameChange("My watch")
            vm.onToggleOption(FilterField.Categories, FilterOption("ransomware", "Ransomware"))
            vm.save()
        }
        rule.waitForIdle()

        rule.onNodeWithText("No answer in time, so this may or may not be saved. Saving it again unchanged will not make a copy.").assertIsDisplayed()
        rule.onNodeWithContentDescription("Back").assertIsEnabled()
    }
}
