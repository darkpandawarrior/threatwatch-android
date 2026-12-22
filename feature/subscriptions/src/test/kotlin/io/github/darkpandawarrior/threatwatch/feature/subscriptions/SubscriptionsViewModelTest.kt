package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import io.github.darkpandawarrior.threatwatch.core.domain.PauseEvent
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.domain.RelativeTime
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.testing.FakeLiveCheck
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.testing.MainDispatcherRule
import io.github.darkpandawarrior.threatwatch.core.testing.subscription
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SubscriptionsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val repo = FakeSubscriptionRepository().apply { list.value = listOf(subscription("a"), subscription("b"), subscription("c")) }
    private val controls = FakeSubscriptionControls()
    private val ticker = FakeMinuteTicker()

    private fun viewModel(savedState: SavedStateHandle = SavedStateHandle()) = SubscriptionsViewModel(repo, controls, CategoryLabels(FakeNewsRepository()), ticker, savedState, FakeLiveCheck())

    /** Puts the list on a pretend screen; the rows pass through the ViewModel on their way, which is how it learns their names. */
    private fun TestScope.show(vm: SubscriptionsViewModel): PagingCollector<Subscription> =
        PagingCollector<Subscription>(backgroundScope, main.testDispatcher) { it.id }.also {
            it.collect(vm.subscriptions)
            runCurrent()
        }

    private fun TestScope.ids(screen: PagingCollector<Subscription>): List<String> {
        runCurrent()
        return screen.keys
    }

    // ---- filter and order --------------------------------------------------------------------------------

    @Test
    fun `the filter and the order survive process death`() =
        runTest {
            val saved = SavedStateHandle()
            val first = viewModel(saved)
            first.onFilter(SubscriptionFilter.Paused)
            first.onOrder(SubscriptionOrder.Name)

            val restored = viewModel(SavedStateHandle(saved.keys().associateWith { saved.get<Any>(it) }))
            runCurrent()
            assertEquals(ListControls(SubscriptionFilter.Paused, SubscriptionOrder.Name), restored.listControls.value)
        }

    @Test
    fun `rapid taps hold the position the row had before the first one`() =
        runTest {
            val vm = viewModel()
            vm.onTogglePause("a", true)
            vm.onTogglePause("a", false)
            vm.onTogglePause("a", true)
            runCurrent()
            assertEquals(mapOf("a" to false), vm.listControls.value.held)
            assertEquals(listOf("a" to true, "a" to false, "a" to true), controls.pauseCalls)
        }

    @Test
    fun `choosing a filter or an order, or refreshing, lets held rows go`() =
        runTest {
            val vm = viewModel()
            val releases = listOf({ vm.onFilter(SubscriptionFilter.Active) }, { vm.onOrder(SubscriptionOrder.Name) }, vm::onRefresh)
            releases.forEach { release ->
                vm.onTogglePause("a", true)
                runCurrent()
                release()
                runCurrent()
                assertTrue(vm.listControls.value.held.isEmpty())
            }
        }

    // ---- pause -------------------------------------------------------------------------------------------

    @Test
    fun `a pause tap reaches the controls with the id and the wanted state`() =
        runTest {
            val vm = viewModel()
            vm.onTogglePause("a", true)
            assertEquals(listOf("a" to true), controls.pauseCalls)
        }

    @Test
    fun `a failed pause shakes the row and tells the screen exactly once`() =
        runTest {
            val vm = viewModel()
            show(vm)
            controls.setState("a", PauseUiState(desired = false, confirmed = false, syncing = false)) // snapped back
            vm.events.test {
                controls.emit(PauseEvent.Failed("a", DataError.Network.Timeout))
                runCurrent()
                assertEquals(SubscriptionsEvent.PauseFailed("a", "Sub a", wantedPaused = true), awaitItem())
                expectNoEvents()
            }
            assertEquals(1, vm.ui.value.shakes["a"])
        }

    @Test
    fun `a failed pause for a row that is not listed is ignored`() =
        runTest {
            val vm = viewModel()
            show(vm)
            vm.events.test {
                controls.emit(PauseEvent.Failed("gone", DataError.Network.Timeout))
                runCurrent()
                expectNoEvents()
            }
            assertTrue(vm.ui.value.shakes.isEmpty())
        }

    @Test
    fun `a failure the user has already been told about elsewhere is not told again`() =
        runTest {
            val vm = viewModel()
            show(vm)
            controls.emit(PauseEvent.Failed("a", DataError.Network.Timeout))
            runCurrent()
            controls.markFailureReported("a") // the detail showed it while the list was not on screen

            vm.events.test {
                runCurrent()
                expectNoEvents()
            }
            assertTrue(vm.ui.value.shakes.isEmpty())
        }

    @Test
    fun `a failure that a retry has since cleared is not told when the list comes back`() =
        runTest {
            val vm = viewModel()
            show(vm)
            controls.emit(PauseEvent.Failed("a", DataError.Network.Timeout))
            runCurrent()
            controls.setState("a", PauseUiState(desired = true, confirmed = true, syncing = false))

            vm.events.test {
                runCurrent()
                expectNoEvents()
            }
        }

    @Test
    fun `telling a failure on the list marks it told`() =
        runTest {
            val vm = viewModel()
            show(vm)
            vm.events.test {
                controls.emit(PauseEvent.Failed("a", DataError.Network.Timeout))
                runCurrent()
                awaitItem()
            }
            assertTrue(controls.pauseStates.value.getValue("a").reported)
        }

    // ---- delete + undo -----------------------------------------------------------------------------------

    @Test
    fun `delete hides the row at once and sends nothing yet`() =
        runTest {
            val vm = viewModel()
            val screen = show(vm)
            vm.onDelete("a")
            assertEquals(listOf("b", "c"), ids(screen))
            assertEquals("a", vm.ui.value.pending?.id)
            assertTrue(controls.deleteCalls.isEmpty())
        }

    @Test
    fun `undo brings the row back and never sends a delete`() =
        runTest {
            val vm = viewModel()
            val screen = show(vm)
            vm.onDelete("a")
            runCurrent()
            vm.onUndo()
            advanceTimeBy(SubscriptionsViewModel.UNDO_WINDOW_MS * 2)
            assertEquals(listOf("a", "b", "c"), ids(screen))
            assertNull(vm.ui.value.pending)
            assertTrue(controls.deleteCalls.isEmpty())
        }

    @Test
    fun `the timeout commits exactly one delete`() =
        runTest {
            val vm = viewModel()
            vm.onDelete("a")
            advanceTimeBy(SubscriptionsViewModel.UNDO_WINDOW_MS - 1)
            runCurrent()
            assertTrue(controls.deleteCalls.isEmpty(), "still inside the undo window")
            advanceTimeBy(2)
            runCurrent()
            assertEquals(listOf("a"), controls.deleteCalls)
            assertNull(vm.ui.value.pending, "the snackbar closes with the window")
            advanceTimeBy(SubscriptionsViewModel.UNDO_WINDOW_MS * 2)
            runCurrent()
            assertEquals(listOf("a"), controls.deleteCalls, "and nothing is sent twice")
        }

    @Test
    fun `the undo window is as long as the system asks`() =
        runTest {
            val vm = viewModel()
            vm.onDelete("a", 30_000L)
            advanceTimeBy(29_999L)
            runCurrent()
            assertTrue(controls.deleteCalls.isEmpty(), "still inside the longer window")
            advanceTimeBy(2)
            runCurrent()
            assertEquals(listOf("a"), controls.deleteCalls)
        }

    @Test
    fun `a second delete commits the first one at once`() =
        runTest {
            val vm = viewModel()
            vm.onDelete("a")
            runCurrent()
            vm.onDelete("b")
            runCurrent()
            assertEquals(listOf("a"), controls.deleteCalls)
            assertEquals("b", vm.ui.value.pending?.id)
            advanceTimeBy(SubscriptionsViewModel.UNDO_WINDOW_MS + 1)
            runCurrent()
            assertEquals(listOf("a", "b"), controls.deleteCalls)
        }

    @Test
    fun `leaving the screen inside the window hands the delete to the application scope`() =
        runTest {
            val vm = viewModel()
            val store = ClearableStore(vm)
            vm.onDelete("a")
            runCurrent()
            store.clear()
            assertEquals(listOf("a"), controls.detachedDeletes)
            assertTrue(controls.deleteCalls.isEmpty())
        }

    @Test
    fun `a delete that fails brings the row back and says so`() =
        runTest {
            controls.deleteResult = { Outcome.Failure(DataError.Network.Server(500)) }
            val vm = viewModel()
            val screen = show(vm)
            vm.events.test {
                vm.onDelete("a")
                advanceTimeBy(SubscriptionsViewModel.UNDO_WINDOW_MS + 1)
                runCurrent()
                assertEquals(SubscriptionsEvent.DeleteFailed("Sub a", DataError.Network.Server(500)), awaitItem())
            }
            assertEquals(listOf("a", "b", "c"), ids(screen))
        }

    // ---- countdown ---------------------------------------------------------------------------------------

    @Test
    fun `the countdown follows the injected ticker, and paused wins`() =
        runTest {
            val fireAt = T0.plus(Duration.ofHours(3).plusMinutes(12))
            val vm = viewModel()
            vm.now.test {
                skipItems(1) // the placeholder before the first tick
                assertEquals(T0, awaitItem())
                assertEquals("in 3h 12m", RelativeTime.untilFire(T0, fireAt, isPaused = false))
                ticker.now.value = T0.plusSeconds(60)
                val next = awaitItem()
                assertEquals("in 3h 11m", RelativeTime.untilFire(next, fireAt, isPaused = false))
                assertEquals("Paused", RelativeTime.untilFire(next, fireAt, isPaused = true))
            }
        }

    @Test
    fun `the pending delete carries the row name for the snackbar`() =
        runTest {
            val vm = viewModel()
            show(vm)
            vm.onDelete("b")
            assertIs<PendingDelete>(vm.ui.value.pending)
            assertEquals("Sub b", vm.ui.value.pending?.name)
        }
}
