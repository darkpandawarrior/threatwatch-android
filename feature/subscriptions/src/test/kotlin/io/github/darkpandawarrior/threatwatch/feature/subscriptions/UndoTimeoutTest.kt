package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.AccessibilityManager
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import kotlin.test.assertEquals

/** The time to undo a delete follows the accessibility "time to take action" setting. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class UndoTimeoutTest {
    @get:Rule val rule = createComposeRule()

    private val repo = FakeSubscriptionRepository().apply { list.value = listOf(subscription("a", "Qilin watch")) }
    private val controls = FakeSubscriptionControls()

    /** A system on which the user asked for thirty seconds to act. */
    private val patient =
        object : AccessibilityManager {
            override fun calculateRecommendedTimeoutMillis(
                originalTimeoutMillis: Long,
                containsIcons: Boolean,
                containsText: Boolean,
                containsControls: Boolean,
            ): Long = if (containsControls) 30_000L else originalTimeoutMillis
        }

    private fun idle(seconds: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))
        rule.waitForIdle()
    }

    @Test
    fun `deleting from the row waits as long as the system recommends`() {
        val vm = SubscriptionsViewModel(repo, controls, CategoryLabels(FakeNewsRepository()), FakeMinuteTicker(), SavedStateHandle(), FakeLiveCheck())
        rule.setScreen {
            CompositionLocalProvider(LocalAccessibilityManager provides patient) {
                SubscriptionsDestination(onOpen = {}, onCreate = {}, viewModel = vm)
            }
        }
        rule.waitForIdle()
        val row = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions))
        val delete = row.fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == "Delete" }
        rule.runOnUiThread { delete.action() }
        rule.waitForIdle()

        idle(29)
        assertEquals(emptyList(), controls.deleteCalls, "still inside the window")
        idle(2)
        assertEquals(listOf("a"), controls.deleteCalls)
    }
}
