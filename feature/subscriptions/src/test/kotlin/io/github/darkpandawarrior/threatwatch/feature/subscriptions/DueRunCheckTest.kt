package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import io.github.darkpandawarrior.threatwatch.core.testing.FakeLiveCheck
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
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Both screens ask for passed next runs: when shown, on coming back, and as the minutes pass. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class DueRunCheckTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val repo = FakeSubscriptionRepository().apply { list.value = listOf(subscription("a")) }
    private val ticker = FakeMinuteTicker()

    private fun awayAndBack() {
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitForIdle()
    }

    private fun assertAsksOnShowResumeAndTick() {
        rule.waitForIdle()
        val shown = repo.dueChecks.size
        assertTrue(shown >= 1, "asked when first shown")

        awayAndBack()
        val back = repo.dueChecks.size
        assertTrue(back > shown, "asked again on resume")

        ticker.now.value = T0.plusSeconds(60)
        rule.waitForIdle()
        assertTrue(repo.dueChecks.size > back, "asked again as the minute passes")
    }

    @Test
    fun `the list asks for passed next runs`() {
        val vm = SubscriptionsViewModel(repo, FakeSubscriptionControls(), CategoryLabels(FakeNewsRepository()), ticker, SavedStateHandle(), FakeLiveCheck())
        rule.setScreen { SubscriptionsDestination(onOpen = {}, onCreate = {}, viewModel = vm) }

        assertAsksOnShowResumeAndTick()
    }

    @Test
    fun `the detail asks for passed next runs`() {
        val handle = SavedStateHandle(mapOf(SubscriptionDetailRoute.Args.ID to "a"))
        val vm = SubscriptionDetailViewModel(repo, FakeSubscriptionControls(), CategoryLabels(FakeNewsRepository()), ticker, handle)
        rule.setScreen { SubscriptionDetailDestination(onBack = {}, onEdit = {}, onOpenStory = { _, _ -> }, viewModel = vm) }

        assertAsksOnShowResumeAndTick()
    }

    @Test
    fun `one passed time is one question from the list`() {
        val vm = SubscriptionsViewModel(repo, FakeSubscriptionControls(), CategoryLabels(FakeNewsRepository()), ticker, SavedStateHandle(), FakeLiveCheck())
        rule.setScreen { SubscriptionsDestination(onOpen = {}, onCreate = {}, viewModel = vm) }
        rule.waitForIdle()

        assertEquals(1, repo.dueChecks.size)
    }
}
