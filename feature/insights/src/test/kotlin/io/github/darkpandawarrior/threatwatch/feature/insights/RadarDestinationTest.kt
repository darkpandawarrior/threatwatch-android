package io.github.darkpandawarrior.threatwatch.feature.insights

import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.SavedStateHandle
import io.github.darkpandawarrior.threatwatch.core.designsystem.testing.TestTheme
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Watch
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.PublishedRange
import io.github.darkpandawarrior.threatwatch.core.testing.FakeLiveCheck
import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionControls
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Duration
import java.time.ZoneOffset

/** The view model and the screen together: what reaches the host when a row is used. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class RadarDestinationTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun comingToTheFrontReadsSubscriptionsAndARowHandsOverItsNameAndWindow() {
        val insights = FakeInsightRepository()
        val akira = listOf(named("a", actors = listOf("Akira")), named("b", actors = listOf("Akira")))
        insights.window = { Outcome.Success(if (it.to == NOW) sample(akira) else sample(quiet("p", 5))) }
        val viewModel =
            RadarViewModel(
                insights,
                FakeNewsRepository(),
                FakeSubscriptionControls(),
                Clock.fixed(NOW, ZoneOffset.UTC),
                SavedStateHandle(),
                FakeLiveCheck(),
                Dispatchers.Unconfined,
            )
        val opened = mutableListOf<FeedFilters>()
        val watched = mutableListOf<Watch>()
        rule.setContent {
            TestTheme {
                RadarDestination(
                    onOpenValue = { opened += it },
                    onWatch = { watched += it },
                    onOpenSubscription = {},
                    onOpenSubscriptions = {},
                    viewModel = viewModel,
                )
            }
        }
        rule.waitForIdle()
        assertEquals(1, insights.subscriptionCalls)

        rule.onNodeWithText("Radar").performClick()
        val row = "Akira: 2 stories, none in the 7 days before"
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText(row))
        rule.onNodeWithText(row).performClick()
        rule.onNodeWithContentDescription("Watch Akira").performClick()

        assertEquals(PublishedRange.Between(NOW - Duration.ofDays(7), NOW), opened.single().published)
        assertEquals("Akira", watched.single().seed?.name)
    }
}
