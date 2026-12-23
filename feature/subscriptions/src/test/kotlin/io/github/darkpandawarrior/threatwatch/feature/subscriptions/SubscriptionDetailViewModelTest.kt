package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import kotlin.test.assertTrue
import io.github.darkpandawarrior.threatwatch.core.domain.PauseEvent
import androidx.lifecycle.SavedStateHandle
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.FilterOption
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.testing.MainDispatcherRule
import io.github.darkpandawarrior.threatwatch.core.testing.subscription
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.TimeZone
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class SubscriptionDetailViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val repo = FakeSubscriptionRepository()
    private val news = FakeNewsRepository()
    private val sub = subscription("s1", name = "Qilin watch")

    private val controls = FakeSubscriptionControls()

    private val insights = FakeInsightRepository()

    private fun viewModel() =
        SubscriptionDetailViewModel(
            repo,
            controls,
            CategoryLabels(news),
            FakeMinuteTicker(),
            SavedStateHandle(mapOf(SubscriptionDetailRoute.Args.ID to "s1")),
            news,
            insights,
        )

    private fun TestScope.state(vm: SubscriptionDetailViewModel): DetailState {
        runCurrent()
        return vm.state.value
    }

    @Test
    fun `both loads start before either completes`() =
        runTest {
            val gate = CompletableDeferred<Unit>().also { repo.gates["get"] = it }
            repo.getResult = { Outcome.Success(sub) }
            val vm = viewModel()
            runCurrent()
            assertEquals(1, repo.getCalls.size, "the subscription load started")
            assertEquals(1, repo.matchesCalls.size, "and the matches load did not wait for it")
            assertEquals(DetailState.Loading, vm.state.value)
            gate.complete(Unit)
            vm.onMatchesState(MatchesLoad.Loaded)
            assertEquals(DetailState.Content(sub, MatchesLoad.Loaded), state(vm))
        }

    @Test
    fun `subscription fails and matches are fine, so the whole screen is an error and retry reloads only the subscription`() =
        runTest {
            repo.getResult = { Outcome.Failure(DataError.Network.Timeout) }
            val vm = viewModel()
            vm.onMatchesState(MatchesLoad.Loaded)
            assertEquals(DetailState.Error(DataError.Network.Timeout), state(vm))

            repo.getResult = { Outcome.Success(sub) }
            vm.retry()
            assertEquals(DetailState.Content(sub, MatchesLoad.Loaded), state(vm))
            assertEquals(2, repo.getCalls.size)
            assertEquals(1, repo.matchesCalls.size, "the matches half was fine and was not reloaded")
        }

    @Test
    fun `subscription is fine and matches fail, so the subscription stays and retry reloads only the matches`() =
        runTest {
            repo.getResult = { Outcome.Success(sub) }
            val vm = viewModel()
            vm.onMatchesState(MatchesLoad.Failed(DataError.Network.Server(503)))
            assertEquals(DetailState.Content(sub, MatchesLoad.Failed(DataError.Network.Server(503))), state(vm))

            vm.retry()
            assertEquals(DetailState.Content(sub, MatchesLoad.Loading), state(vm))
            assertEquals(1, repo.getCalls.size, "the subscription was fine and was not reloaded")
            assertEquals(2, repo.matchesCalls.size)
        }

    @Test
    fun `both fail, so the screen is an error and retry reloads both halves`() =
        runTest {
            repo.getResult = { Outcome.Failure(DataError.Network.NoConnection) }
            val vm = viewModel()
            vm.onMatchesState(MatchesLoad.Failed(DataError.Network.NoConnection))
            assertEquals(DetailState.Error(DataError.Network.NoConnection), state(vm))

            repo.getResult = { Outcome.Success(sub) }
            vm.retry()
            // The subscription is back; the matches reload is under way and has not answered yet.
            assertEquals(DetailState.Content(sub, MatchesLoad.Loading), state(vm))
            assertEquals(2, repo.getCalls.size)
            assertEquals(2, repo.matchesCalls.size)
        }

    @Test
    fun `no matches is an empty section, not an error`() =
        runTest {
            repo.getResult = { Outcome.Success(sub) }
            val vm = viewModel()
            vm.onMatchesState(MatchesLoad.Empty)
            assertEquals(DetailState.Content(sub, MatchesLoad.Empty), state(vm))
        }

    @Test
    fun `the chart is counted again when the day or the zone has changed`() =
        runTest {
            repo.getResult = { Outcome.Success(sub) }
            val before = TimeZone.getDefault()
            try {
                TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
                val vm = viewModel()
                backgroundScope.launch { vm.activity.collect { } }
                val today = LocalDate.now(ZoneId.of("UTC"))
                val noon = today.atTime(12, 0).toInstant(ZoneOffset.UTC)

                fun counted(at: Instant): LocalDate {
                    vm.onShown(at)
                    runCurrent()
                    return (vm.activity.value as MatchActivity.Loaded).today
                }
                runCurrent()
                assertEquals(today, counted(noon))
                assertEquals(1, insights.calls.size, "the same day is not counted again")

                val tomorrow = noon.plus(1, ChronoUnit.DAYS)
                assertEquals(today.plusDays(1), counted(tomorrow))
                assertEquals(2, insights.calls.size)

                TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"))
                counted(tomorrow)
                assertEquals(3, insights.calls.size)
                assertEquals(LocalTime.MIDNIGHT, insights.calls.last().from.atZone(ZoneId.of("Asia/Kolkata")).toLocalTime())
            } finally {
                TimeZone.setDefault(before)
            }
        }

    // ---- the policy as a pure function -------------------------------------------------------------------------

    @Test
    fun `the reducer waits for the subscription whatever the matches say`() {
        assertEquals(DetailState.Loading, reduceDetail(null, MatchesLoad.Loaded))
        assertEquals(DetailState.Loading, reduceDetail(null, MatchesLoad.Failed(DataError.NotFound)))
    }

    @Test
    fun `the reducer fails the screen when the subscription failed, whatever the matches say`() {
        val failure = Outcome.Failure(DataError.NotFound)
        assertEquals(DetailState.Error(DataError.NotFound), reduceDetail(failure, MatchesLoad.Loaded))
        assertEquals(DetailState.Error(DataError.NotFound), reduceDetail(failure, MatchesLoad.Empty))
    }

    @Test
    fun `the reducer keeps the subscription and passes the matches section through`() {
        val ok = Outcome.Success(sub)
        listOf(MatchesLoad.Loading, MatchesLoad.Loaded, MatchesLoad.Empty, MatchesLoad.Failed(DataError.Network.Timeout)).forEach {
            assertEquals(DetailState.Content(sub, it), reduceDetail(ok, it))
        }
    }

    @Test
    fun categoryIdsResolveToTheirSectionLabels() =
        runTest {
            news.filterResult = { field, _ ->
                if (field == FilterField.Categories) Outcome.Success(listOf(FilterOption("ransomware_activity", "Ransomware Activity"))) else Outcome.Success(emptyList())
            }
            val vm = viewModel()
            runCurrent()
            assertEquals(mapOf("ransomware_activity" to "Ransomware Activity"), vm.categoryLabels.value)
        }

    @Test
    fun aFailedLabelLookupLeavesTheRawIds() =
        runTest {
            news.filterResult = { _, _ -> Outcome.Failure(DataError.Network.Timeout) }
            val vm = viewModel()
            runCurrent()
            assertEquals(emptyMap(), vm.categoryLabels.value)
        }

    @Test
    fun `the match count is the server's, unknown until a page lands and again while filters reload`() =
        runTest {
            val vm = viewModel()
            runCurrent()
            assertNull(vm.matchCount.value)

            repo.matchesTotal = { 37 }
            vm.retryMatches()
            val watching = launch { vm.matches.collect { } }
            runCurrent()
            assertEquals(37, vm.matchCount.value)

            repo.matchesTotal = { null }
            vm.retryMatches()
            runCurrent()
            assertNull(vm.matchCount.value)
            watching.cancel()
        }

    @Test
    fun `one category lookup serves every screen`() =
        runTest {
            news.filterResult = { _, _ -> Outcome.Success(listOf(FilterOption("ransomware_activity", "Ransomware Activity"))) }
            val labels = CategoryLabels(news)
            assertEquals(labels.get(), labels.get())
            assertEquals(1, news.filterCalls.size)
        }

    private fun TestScope.shownError(vm: SubscriptionDetailViewModel): DataError? {
        runCurrent()
        return vm.pauseState.value?.lastError
    }

    @Test
    fun `a failed pause is shown here, stays while the screen holds it, and is marked told`() =
        runTest {
            val vm = viewModel()
            backgroundScope.launch { vm.pauseState.collect { } }
            controls.emit(PauseEvent.Failed("s1", DataError.Network.Timeout))
            assertEquals(DataError.Network.Timeout, shownError(vm))

            vm.onFailureShown()

            assertEquals(DataError.Network.Timeout, shownError(vm))
            assertTrue(controls.pauseStates.value.getValue("s1").reported)
        }

    @Test
    fun `a failure the list already told is not told again here`() =
        runTest {
            controls.emit(PauseEvent.Failed("s1", DataError.Network.Timeout))
            controls.markFailureReported("s1")
            val vm = viewModel()
            backgroundScope.launch { vm.pauseState.collect { } }

            assertNull(shownError(vm))
        }


    @Test
    fun `a delete runs once and ends as done`() =
        runTest {
            repo.getResult = { Outcome.Success(sub) }
            val vm = viewModel()
            runCurrent()
            vm.delete()
            assertEquals(Deletion.Running, vm.deletion.value)
            vm.delete()
            runCurrent()
            assertEquals(listOf("s1"), controls.deleteCalls)
            assertEquals(Deletion.Done, vm.deletion.value)
        }

    @Test
    fun `a failed delete says why and can be tried again`() =
        runTest {
            repo.getResult = { Outcome.Success(sub) }
            controls.deleteResult = { Outcome.Failure(DataError.Network.Timeout) }
            val vm = viewModel()
            vm.delete()
            runCurrent()
            assertEquals(Deletion.Failed(DataError.Network.Timeout), vm.deletion.value)

            controls.deleteResult = { Outcome.Success(Unit) }
            vm.delete()
            runCurrent()
            assertEquals(Deletion.Done, vm.deletion.value)
        }
}
