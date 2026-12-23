package io.github.darkpandawarrior.threatwatch.feature.alerts

import androidx.lifecycle.SavedStateHandle
import io.github.darkpandawarrior.threatwatch.core.domain.WindowMatches
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.ExportState
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.PushWindow
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.testing.MainDispatcherRule
import io.github.darkpandawarrior.threatwatch.core.testing.subscription
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AlertsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val repo = FakeSubscriptionRepository()
    private val at = Instant.parse("2026-12-22T09:00:00Z")

    private fun window(matched: Int) = PushWindow("w1", at, at.plusSeconds(21_600), matched, at.plusSeconds(21_700))

    private fun cards(n: Int) = List(n) { StoryCard("k$it", "Story $it", "glance", at.plusSeconds(it * 60L), "Ransomware", 3) }

    private fun route() = SavedStateHandle(mapOf(AlertsRoute.Args.SUBSCRIPTION_ID to "s1", AlertsRoute.Args.WINDOW_ID to "w1"))

    private val clock = Clock.fixed(Instant.parse("2026-12-22T20:00:00.750Z"), ZoneOffset.UTC)

    private fun viewModel(savedState: SavedStateHandle = route()) = AlertsViewModel(repo, FakeNewsRepository(), savedState, clock)

    @Test
    fun `export reads each listed story and leaves out what may not be shared`() =
        runTest {
            val news = FakeNewsRepository()
            news.storyResults = ArrayDeque(listOf(Outcome.Success(full("k0", Tlp.Green)), Outcome.Success(full("k1", Tlp.Red))))
            repo.windowResult = { _, _ -> Outcome.Success(WindowMatches(window(250), cards(3))) }
            val vm = AlertsViewModel(repo, news, route(), clock)
            advanceUntilIdle()

            vm.openExport()
            advanceUntilIdle()

            val summary = assertIs<ExportState.Ready>(vm.exportState.value).summary
            assertEquals(listOf(1, 1, 1, 3, 250), listOf(summary.included, summary.red, summary.unread, summary.loaded, summary.total))
        }

    private fun full(
        key: String,
        tlp: Tlp,
    ) = Story(key, key, "", "", null, tlp, false, emptyList(), "Ransomware", emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), at, null, "", null, 1)

    @Test
    fun `every section starts open and a folded one survives process death`() =
        runTest {
            val saved = route()
            val first = viewModel(saved)
            assertTrue(first.collapsed.value.isEmpty())
            first.onExpandedChange("Ransomware", expanded = false)
            first.onExpandedChange("Vulnerabilities", expanded = false)
            first.onExpandedChange("Ransomware", expanded = true)

            val restored = viewModel(SavedStateHandle(saved.keys().associateWith { saved.get<Any>(it) }))
            assertEquals(listOf("Vulnerabilities"), restored.collapsed.value)
        }

    @Test
    fun `the stories do not wait for the subscription's name`() =
        runTest {
            val gate = CompletableDeferred<Unit>().also { repo.gates["get"] = it }
            repo.getResult = { Outcome.Success(subscription("s1", "Incident alert")) }
            repo.windowResult = { _, _ -> Outcome.Success(WindowMatches(window(3), cards(3))) }
            val vm = viewModel()
            advanceUntilIdle()
            assertIs<AlertsState.Loaded>(vm.state.value)
            assertNull(vm.subscriptionName.value)
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals("Incident alert", vm.subscriptionName.value)
        }

    @Test
    fun `loading becomes the window with its stories`() =
        runTest {
            val gate = CompletableDeferred<Unit>().also { repo.gates["window"] = it }
            repo.windowResult = { _, _ -> Outcome.Success(WindowMatches(window(3), cards(3))) }
            val vm = viewModel()
            runCurrent()
            assertEquals(AlertsState.Loading, vm.state.value)
            assertEquals(listOf("s1" to "w1"), repo.windowCalls)
            gate.complete(Unit)
            advanceUntilIdle()
            val loaded = assertIs<AlertsState.Loaded>(vm.state.value)
            assertEquals(3, loaded.shown)
            assertFalse(loaded.isPartial)
        }

    @Test
    fun `a failure can be retried and then succeeds`() =
        runTest {
            repo.windowResult = { _, _ -> Outcome.Failure(DataError.Network.Server(503)) }
            val vm = viewModel()
            advanceUntilIdle()
            val failed = assertIs<AlertsState.Failed>(vm.state.value)
            assertTrue(failed.canRetry)
            repo.windowResult = { _, _ -> Outcome.Success(WindowMatches(window(1), cards(1))) }
            val gate = CompletableDeferred<Unit>().also { repo.gates["window"] = it }
            vm.retry()
            runCurrent()
            assertEquals(AlertsState.Loading, vm.state.value)
            gate.complete(Unit)
            advanceUntilIdle()
            assertIs<AlertsState.Loaded>(vm.state.value)
            assertEquals(2, repo.windowCalls.size)
        }

    @Test
    fun `a window that is gone offers no retry and a retry call does nothing`() =
        runTest {
            repo.windowResult = { _, _ -> Outcome.Failure(DataError.NotFound) }
            val vm = viewModel()
            advanceUntilIdle()
            val failed = assertIs<AlertsState.Failed>(vm.state.value)
            assertEquals(DataError.NotFound, failed.error)
            assertFalse(failed.canRetry)
            vm.retry()
            advanceUntilIdle()
            assertEquals(1, repo.windowCalls.size)
        }

    @Test
    fun `a window past the 200 cap says showing 200 of 250`() =
        runTest {
            repo.windowResult = { _, _ -> Outcome.Success(WindowMatches(window(250), cards(200))) }
            val vm = viewModel()
            advanceUntilIdle()
            val loaded = assertIs<AlertsState.Loaded>(vm.state.value)
            assertTrue(loaded.isPartial)
            assertEquals(200, loaded.shown)
            assertEquals(250, loaded.total)
        }

    @Test
    fun `an empty window is loaded, not an error`() =
        runTest {
            repo.windowResult = { _, _ -> Outcome.Success(WindowMatches(window(0), emptyList())) }
            val vm = viewModel()
            advanceUntilIdle()
            assertEquals(0, assertIs<AlertsState.Loaded>(vm.state.value).shown)
        }

    @Test
    fun `the name follows a rename and stays unknown when the subscription cannot be read`() =
        runTest {
            repo.getResult = { Outcome.Failure(DataError.Network.Timeout) }
            val vm = viewModel()
            advanceUntilIdle()
            assertNull(vm.subscriptionName.value)
            repo.list.value = listOf(subscription("s1", "Renamed"))
            advanceUntilIdle()
            assertEquals("Renamed", vm.subscriptionName.value)
        }

    @Test
    fun `ages are measured from the load, to the whole second`() =
        runTest {
            repo.windowResult = { _, _ -> Outcome.Success(WindowMatches(window(1), cards(1))) }
            val vm = viewModel()
            advanceUntilIdle()
            assertEquals(Instant.parse("2026-12-22T20:00:00Z"), assertIs<AlertsState.Loaded>(vm.state.value).now)
        }
}
