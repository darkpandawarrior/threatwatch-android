package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import android.provider.Settings
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.lifecycle.SavedStateHandle
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.MotionClock
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.ProvideMotionClock
import io.github.darkpandawarrior.threatwatch.core.designsystem.testing.TestTheme
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.testing.FakeLiveCheck
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.testing.scaleResult
import io.github.darkpandawarrior.threatwatch.core.testing.scaleSeed
import io.github.darkpandawarrior.threatwatch.core.testing.subscription
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.onStart
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalTime
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.measureTime

/**
 * 500 subscriptions on the real list screen and view model: only the rows in sight are built, one ticker and one
 * motion clock serve them all, and every filter and order covers the whole list. The times are this machine's
 * under Robolectric, not a phone's.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class SubscriptionsScaleTest {
    @get:Rule val rule = createComposeRule()

    private class CountingTicker : MinuteTicker {
        val now = MutableStateFlow(T0)
        var collections = 0

        override fun ticks(): Flow<Instant> = now.onStart { collections++ }
    }

    private fun rows() = rule.onAllNodes(hasContentDescription("Alerts for", substring = true)).fetchSemanticsNodes().size

    @Test
    fun `500 subscriptions list, filter and sort on one ticker and one clock`() {
        val seed = scaleSeed("subscriptions", 8008)
        val random = Random(seed)
        val app = RuntimeEnvironment.getApplication()
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        val repository = FakeSubscriptionRepository()
        repository.list.value =
            (0 until SIZE).map { index ->
                val due = T0.plusSeconds(random.nextLong(60, 40 * 86_400L))
                subscription(
                    id = "s$index",
                    name = "Watch %03d".format(index),
                    isPaused = random.nextInt(4) == 0,
                    cadence = if (index % 5 == 0) Cadence.Realtime else Cadence.Daily(LocalTime.of(index % 24, 0)),
                    nextFireAt = if (index % 5 == 0) null else due,
                )
            }
        val all = repository.list.value
        val paused = all.count { it.isPaused }
        val ticker = CountingTicker()
        val clock = MotionClock()
        val viewModel =
            SubscriptionsViewModel(repository, FakeSubscriptionControls(), CategoryLabels(FakeNewsRepository()), ticker, SavedStateHandle(), FakeLiveCheck())

        val first =
            measureTime {
                rule.setContent { TestTheme { ProvideMotionClock(clock) { SubscriptionsDestination(onOpen = {}, onCreate = {}, viewModel = viewModel) } } }
                rule.onNodeWithText("All $SIZE").assertExists()
            }
        rule.onNodeWithText("Active ${SIZE - paused}").assertExists()
        var mostRows = rows()
        var mostReaders = clock.users

        val scrolls =
            measureTime {
                repeat(SCROLLS) {
                    rule.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasContentDescription("Alerts for", substring = true)))
                        .performScrollToIndex(random.nextInt(SIZE))
                    rule.waitForIdle()
                    ticker.now.value = ticker.now.value.plusSeconds(60)
                    rule.waitForIdle()
                    mostRows = maxOf(mostRows, rows())
                    mostReaders = maxOf(mostReaders, clock.users)
                }
            }
        val filter =
            measureTime {
                rule.onNodeWithText("Paused $paused").performClick()
                rule.waitForIdle()
            }
        val order =
            measureTime {
                rule.onNodeWithText("Sort: Newest").performClick()
                rule.onNodeWithText("Name").performClick()
                rule.waitForIdle()
            }
        rule.onNodeWithText(all.first { it.isPaused }.name).assertExists("the first paused name leads the list")

        assertTrue(mostRows in 1..MOST_ROWS, "seed $seed: $mostRows rows built at once")
        assertTrue(mostReaders <= MOST_ROWS * 2, "seed $seed: $mostReaders parts reading the clock")
        assertEquals(1, ticker.collections, "seed $seed: one shared ticker")
        scaleResult(
            "subscriptions",
            "rows=$SIZE paused=$paused mostRowsBuilt=$mostRows mostClockReaders=$mostReaders tickerCollections=${ticker.collections} " +
                "first=$first scrollsAndTicks=$SCROLLS in $scrolls filter=$filter sort=$order",
        )
    }

    private companion object {
        const val SIZE = 500
        const val SCROLLS = 50
        const val MOST_ROWS = 30
    }
}
