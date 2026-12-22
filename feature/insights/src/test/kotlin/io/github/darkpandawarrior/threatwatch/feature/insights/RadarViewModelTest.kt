package io.github.darkpandawarrior.threatwatch.feature.insights

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import androidx.lifecycle.SavedStateHandle
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Comparison
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Coverage
import io.github.darkpandawarrior.threatwatch.core.domain.insight.EntityField
import io.github.darkpandawarrior.threatwatch.core.domain.insight.ValueCount
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Section
import io.github.darkpandawarrior.threatwatch.core.testing.FakeLiveCheck
import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.testing.MainDispatcherRule
import io.github.darkpandawarrior.threatwatch.core.testing.WindowCall
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.test.TestScope
import java.time.Clock
import java.time.Duration
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class RadarViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val insights = FakeInsightRepository()
    private val news = FakeNewsRepository()
    private val controls = FakeSubscriptionControls()
    private val live = FakeLiveCheck()

    /** With a fraction of a second, which a load must cut off. */
    private val clock = Clock.fixed(NOW.plusMillis(750), ZoneOffset.UTC)

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle()) = RadarViewModel(insights, news, controls, clock, saved, live, main.testDispatcher)

    private val week = Duration.ofDays(7)
    private val akira = listOf(named("a", actors = listOf("Akira")), named("b", actors = listOf("Akira")))

    /** Akira in two stories this window and none of the five before. */
    private fun answer(call: WindowCall) = Outcome.Success(if (call.to == NOW) sample(akira) else sample(quiet("p", 5)))

    private fun RadarViewModel.coverage() = state.value.rows.single().coverage

    @Test
    fun `it asks for the window and the one before it, from one reading of the clock cut to seconds`() =
        runTest {
            viewModel()
            advanceUntilIdle()
            assertEquals(
                setOf(WindowCall(NOW - week, NOW), WindowCall(NOW - week - week, NOW - week)),
                insights.windowCalls.toSet(),
            )
        }

    @Test
    fun `changing the window cancels the older load`() =
        runTest {
            val finished = mutableListOf<WindowCall>()
            insights.window = { call ->
                // The first window asked for, seven days, is slow.
                if (Duration.between(call.from, call.to) == week) delay(10_000)
                finished += call
                Outcome.Success(sample(quiet("s", Duration.between(call.from, call.to).toDays().toInt())))
            }
            val viewModel = viewModel()
            runCurrent()

            viewModel.onWindow(RadarWindow.Day)
            advanceUntilIdle()

            assertEquals(RadarWindow.Day, viewModel.state.value.window)
            assertEquals(1, (viewModel.state.value.current as Half.Loaded).sample.serverCount)
            assertEquals(listOf(Duration.ofDays(1), Duration.ofDays(1)), finished.map { Duration.between(it.from, it.to) })
        }

    @Test
    fun `picking the window already shown loads nothing`() =
        runTest {
            val viewModel = viewModel()
            advanceUntilIdle()
            viewModel.onWindow(RadarWindow.Week)
            advanceUntilIdle()
            assertEquals(2, insights.windowCalls.size)
        }

    @Test
    fun `a failed earlier half leaves the current one and retries alone`() =
        runTest {
            insights.window = { if (it.to == NOW) Outcome.Success(sample(akira)) else Outcome.Failure(DataError.Network.Timeout) }
            val viewModel = viewModel()
            advanceUntilIdle()
            assertEquals(Half.Failed, viewModel.state.value.previous)
            assertEquals(listOf(ValueCount("Akira", 2)), viewModel.state.value.values)

            insights.windowCalls.clear()
            insights.window = ::answer
            viewModel.retryPrevious()
            advanceUntilIdle()

            assertEquals(listOf(WindowCall(NOW - week - week, NOW - week)), insights.windowCalls)
            assertEquals("Akira", viewModel.state.value.rows.single().standout.name)
        }

    @Test
    fun `a failed current half leaves the earlier one and retries alone`() =
        runTest {
            insights.window = { if (it.to == NOW) Outcome.Failure(DataError.Network.Timeout) else Outcome.Success(sample(quiet("p", 5))) }
            val viewModel = viewModel()
            advanceUntilIdle()
            assertEquals(Half.Failed, viewModel.state.value.current)
            assertEquals(Half.Loaded(sample(quiet("p", 5))), viewModel.state.value.previous)

            insights.windowCalls.clear()
            insights.window = ::answer
            viewModel.retryCurrent()
            advanceUntilIdle()

            assertEquals(listOf(WindowCall(NOW - week, NOW)), insights.windowCalls)
            assertEquals(1, viewModel.state.value.rows.size)
        }

    @Test
    fun `nothing is claimed about coverage until the whole subscription list has been read`() =
        runTest {
            insights.window = ::answer
            val viewModel = viewModel()
            advanceUntilIdle()
            assertEquals(Coverage.Silent, viewModel.coverage())

            // What a failed second page comes to.
            insights.subscriptions = { Outcome.Failure(DataError.Network.Server(500)) }
            viewModel.refreshSubscriptions()
            advanceUntilIdle()
            assertEquals(Coverage.Silent, viewModel.coverage())

            insights.subscriptions = { Outcome.Success(emptyList()) }
            viewModel.refreshSubscriptions()
            advanceUntilIdle()
            assertEquals(Coverage.Uncovered, viewModel.coverage())
        }

    @Test
    fun `categories in use without section labels keep it silent, and labels that arrive settle it`() =
        runTest {
            insights.window = ::answer
            insights.subscriptions = { Outcome.Success(listOf(subscription("s1", "News", FilterField.Categories, "vulnerabilities"))) }
            news.sectionsResults = ArrayDeque(listOf(Outcome.Failure(DataError.Network.Timeout)))
            val viewModel = viewModel()
            viewModel.refreshSubscriptions()
            advanceUntilIdle()
            assertEquals(Coverage.Silent, viewModel.coverage())

            news.sectionsResults =
                ArrayDeque(
                    listOf(
                        Outcome.Success(listOf(Section("vulnerabilities", "Vulnerabilities"), Section("ransomware", "Ransomware"))),
                    ),
                )
            viewModel.refreshSubscriptions()
            advanceUntilIdle()
            // The fixture stories are in Ransomware, which this subscription does not take.
            assertEquals(Coverage.Uncovered, viewModel.coverage())
        }

    @Test
    fun `a pause counts once the server has confirmed it`() =
        runTest {
            val all = subscription("s1", "All", FilterField.Actors, "Akira")
            insights.window = ::answer
            insights.subscriptions = { Outcome.Success(listOf(all)) }
            val viewModel = viewModel()
            viewModel.refreshSubscriptions()
            advanceUntilIdle()
            assertEquals(Coverage.Silent, viewModel.coverage())

            controls.setState("s1", PauseUiState(desired = true, confirmed = false, syncing = true))
            advanceUntilIdle()
            assertEquals(Coverage.Silent, viewModel.coverage())

            controls.setState("s1", PauseUiState(desired = true, confirmed = true, syncing = false))
            advanceUntilIdle()
            assertEquals(Coverage.PausedOnly(listOf(all.copy(isPaused = true))), viewModel.coverage())
        }

    @Test
    fun `the window and the picks come back after process death`() =
        runTest {
            val saved = SavedStateHandle()
            val first = viewModel(saved)
            first.onWindow(RadarWindow.Month)
            first.onField(EntityField.Cve)
            first.onShowAllRows()
            first.onShowAllValues()
            advanceUntilIdle()
            insights.windowCalls.clear()

            // What the system hands a recreated ViewModel: the same keys and values.
            val restored = viewModel(SavedStateHandle(saved.keys().associateWith { saved.get<Any>(it) }))
            advanceUntilIdle()

            val state = restored.state.value
            assertEquals(RadarWindow.Month, state.window)
            assertEquals(EntityField.Cve, state.field)
            assertEquals(true to true, state.allRows to state.allValues)
            assertEquals(Duration.ofDays(30), insights.windowCalls.first().let { Duration.between(it.from, it.to) })
        }

    @Test
    fun `a window with nothing earlier says so instead of listing`() =
        runTest {
            insights.window = { Outcome.Success(if (it.to == NOW) sample(akira) else sample(emptyList())) }
            val viewModel = viewModel()
            advanceUntilIdle()
            assertEquals(Comparison.NothingBefore, viewModel.state.value.comparison)
        }

    /** Collects the state as the screen does while it is up. */
    private fun TestScope.shown(viewModel: RadarViewModel) = backgroundScope.launch { viewModel.state.collect() }.also { runCurrent() }

    @Test
    fun `stories found by the live check are read again while the radar is shown`() =
        runTest {
            var found = quiet("p", 5)
            insights.window = { call -> Outcome.Success(if (call.to == NOW) sample(found) else sample(quiet("p", 5))) }
            val viewModel = viewModel()
            shown(viewModel)
            advanceUntilIdle()
            insights.windowCalls.clear()

            found = akira
            live.found("a", "b")
            advanceUntilIdle()

            assertEquals(2, insights.windowCalls.size)
            assertEquals(akira, (viewModel.state.value.current as Half.Loaded).sample.stories)
        }

    @Test
    fun `a radar out of sight waits and reads once when it is shown again`() =
        runTest {
            val viewModel = viewModel()
            val screen = shown(viewModel)
            advanceUntilIdle()
            screen.cancel()
            runCurrent()
            insights.windowCalls.clear()

            live.found("a")
            live.found("b")
            advanceUntilIdle()
            assertEquals(0, insights.windowCalls.size)

            shown(viewModel)
            advanceUntilIdle()
            assertEquals(2, insights.windowCalls.size)
        }

    @Test
    fun `the numbers stay while they are read again, and when that read fails`() =
        runTest {
            insights.window = ::answer
            val viewModel = viewModel()
            shown(viewModel)
            advanceUntilIdle()
            val before = viewModel.state.value

            insights.window = {
                delay(1_000)
                Outcome.Failure(DataError.Network.NoConnection)
            }
            live.found("a")
            runCurrent()
            assertEquals("while reading", before, viewModel.state.value)
            advanceUntilIdle()
            assertEquals("after it failed", before, viewModel.state.value)
        }

    @Test
    fun `the comparison is worked out on the default dispatcher, not on the main thread`() =
        runTest {
            insights.window = ::answer
            // Its own scheduler, so nothing sent to it runs until the test says so.
            val compute = StandardTestDispatcher(TestCoroutineScheduler())
            val vm = RadarViewModel(insights, news, controls, clock, SavedStateHandle(), live, compute)
            advanceUntilIdle()
            assertTrue("the main thread has nothing more to do, and no rows yet", vm.state.value.rows.isEmpty())

            compute.scheduler.advanceUntilIdle()
            advanceUntilIdle()

            assertEquals(listOf("Akira"), vm.state.value.rows.map { it.standout.name })
        }
}
