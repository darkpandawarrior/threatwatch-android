package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.SavedStateHandle
import io.github.darkpandawarrior.threatwatch.core.domain.PauseEvent
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.testing.subscription
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertTrue

/** The detail screen, shown to the user, is what marks a failed pause as told. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class FailureShownTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun `the banner on the detail marks the failure told`() {
        val repo = FakeSubscriptionRepository().apply { list.value = listOf(subscription("a", "Qilin watch")) }
        val controls = FakeSubscriptionControls()
        controls.emit(PauseEvent.Failed("a", DataError.Network.Timeout))
        val handle = SavedStateHandle(mapOf(SubscriptionDetailRoute.Args.ID to "a"))
        val vm = SubscriptionDetailViewModel(repo, controls, CategoryLabels(FakeNewsRepository()), FakeMinuteTicker(), handle, FakeNewsRepository(), FakeInsightRepository())

        rule.setScreen { SubscriptionDetailDestination(onBack = {}, onEdit = {}, onOpenStory = { _, _ -> }, viewModel = vm) }
        rule.waitForIdle()

        rule.onNodeWithText("Couldn't pause Qilin watch").assertIsDisplayed()
        assertTrue(controls.pauseStates.value.getValue("a").reported)
    }
}
