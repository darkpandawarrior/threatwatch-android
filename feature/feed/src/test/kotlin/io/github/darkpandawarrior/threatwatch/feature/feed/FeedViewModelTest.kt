package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.lifecycle.SavedStateHandle
import io.github.darkpandawarrior.threatwatch.core.domain.FeedFreshness
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Section
import io.github.darkpandawarrior.threatwatch.core.testing.FakeFeedCacheStatus
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class FeedViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val repo = FakeNewsRepository()
    private val cache = FakeFeedCacheStatus()

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle()) = FeedViewModel(repo, cache, saved)

    @Test
    fun `keystrokes inside the debounce window make exactly one request`() = runTest {
        val vm = viewModel()
        PagingCollector(backgroundScope, main.testDispatcher).collect(vm.feed)
        runCurrent()
        assertEquals(listOf(""), repo.feedCalls.map { it.text }, "the empty feed loads at once")

        // Five keystrokes 100 ms apart: each one restarts the 300 ms timer.
        listOf("q", "qi", "qil", "qili", "qilin").forEach {
            vm.onQueryChange(it)
            advanceTimeBy(100)
            runCurrent()
        }
        advanceTimeBy(150) // 250 ms since the last keystroke: still waiting
        runCurrent()
        assertEquals(listOf(""), repo.feedCalls.map { it.text }, "no request while the user is still typing")

        advanceTimeBy(60) // 310 ms: the pause elapsed
        runCurrent()
        assertEquals(listOf("", "qilin"), repo.feedCalls.map { it.text })
    }

    @Test
    fun `an older slow query never replaces a newer one`() = runTest {
        // "a" takes a full second to answer, "ab" answers in 10 ms.
        repo.feedDelayMs = { if (it.text == "a") 1_000 else 10 }
        val vm = viewModel()
        val screen = PagingCollector(backgroundScope, main.testDispatcher)
        screen.collect(vm.feed)
        runCurrent()

        vm.onQueryChange("a")
        advanceTimeBy(310)
        runCurrent()
        assertEquals("a", repo.feedCalls.last().text, "the slow query is in flight")

        vm.onQueryChange("ab")
        advanceTimeBy(310)
        runCurrent()
        advanceTimeBy(5_000) // long past when "a" would have answered
        runCurrent()

        assertEquals(listOf("|ab"), screen.keys, "the screen shows the newer query's answer")
        assertEquals(listOf("", "ab"), repo.feedCompleted.map { it.text }, "the slow query was cancelled, not just ignored")
    }

    @Test
    fun `selecting a section starts a fresh query at once and keeps the search text`() = runTest {
        val vm = viewModel()
        val screen = PagingCollector(backgroundScope, main.testDispatcher)
        screen.collect(vm.feed)
        runCurrent()

        vm.onSectionSelected("ransomware")
        runCurrent() // no virtual time passes: a tap is not debounced
        assertEquals(FeedQuery("ransomware", ""), repo.feedCalls.last())
        assertEquals(listOf("ransomware|"), screen.keys, "paging reset to the new section's first page")

        vm.onQueryChange("qilin")
        advanceTimeBy(310)
        runCurrent()
        assertEquals(FeedQuery("ransomware", "qilin"), repo.feedCalls.last())

        vm.onSectionSelected(null)
        runCurrent()
        assertEquals(FeedQuery(null, "qilin"), repo.feedCalls.last())
    }

    @Test
    fun `clearing the search reloads immediately and re-selecting the same text does nothing`() = runTest {
        val vm = viewModel()
        PagingCollector(backgroundScope, main.testDispatcher).collect(vm.feed)
        runCurrent()
        vm.onQueryChange("x")
        advanceTimeBy(310)
        runCurrent()
        val before = repo.feedCalls.size

        vm.onQueryChange("x ") // trims to the same query
        advanceTimeBy(500)
        runCurrent()
        assertEquals(before, repo.feedCalls.size, "distinctUntilChanged drops an identical query")

        vm.onQueryChange("")
        runCurrent()
        assertEquals("", repo.feedCalls.last().text, "clearing is not debounced")
    }

    @Test
    fun `a saved query and section are restored after process death`() = runTest {
        val vm = viewModel(SavedStateHandle(mapOf("query" to "qilin", "section" to "ransomware")))
        PagingCollector(backgroundScope, main.testDispatcher).collect(vm.feed)
        advanceTimeBy(310)
        runCurrent()
        assertEquals(FeedQuery("ransomware", "qilin"), repo.feedCalls.last())
        assertEquals("qilin", vm.query.value)
    }

    @Test
    fun `sections load once and a failure can be retried`() = runTest {
        repo.sectionsResults = ArrayDeque(listOf(Outcome.Failure(DataError.Network.NoConnection), Outcome.Success(listOf(Section("r", "Ransomware")))))
        val vm = viewModel()
        runCurrent()
        assertEquals(SectionsState.Failed(DataError.Network.NoConnection), vm.sections.value)

        vm.loadSections()
        runCurrent()
        assertEquals(SectionsState.Loaded(listOf(Section("r", "Ransomware"))), vm.sections.value)

        vm.loadSections() // already loaded: no second fetch
        runCurrent()
        assertIs<SectionsState.Loaded>(vm.sections.value)
    }

    @Test
    fun `the offline banner shows the saved copy's time and clears when the feed is live again`() = runTest {
        val vm = viewModel()
        vm.offlineSince.onEach { }.launchIn(backgroundScope)
        runCurrent()
        assertNull(vm.offlineSince.value)

        val fetchedAt = Instant.parse("2026-12-22T14:05:00Z")
        cache.state.value = FeedFreshness.Offline(fetchedAt)
        runCurrent()
        assertEquals(fetchedAt, vm.offlineSince.value)

        cache.state.value = FeedFreshness.Live
        runCurrent()
        assertNull(vm.offlineSince.value, "a successful retry removes the banner")
    }

    @Test
    fun `the banner hides for a section or a search, which are never cached`() = runTest {
        val vm = viewModel()
        vm.offlineSince.onEach { }.launchIn(backgroundScope)
        cache.state.value = FeedFreshness.Offline(Instant.parse("2026-12-22T14:05:00Z"))
        runCurrent()
        assertEquals(Instant.parse("2026-12-22T14:05:00Z"), vm.offlineSince.value)

        vm.onSectionSelected("ransomware")
        runCurrent()
        assertNull(vm.offlineSince.value)
        vm.onSectionSelected(null)
        runCurrent()
        assertEquals(Instant.parse("2026-12-22T14:05:00Z"), vm.offlineSince.value, "back to the plain feed: the notice returns")

        vm.onQueryChange("qilin")
        runCurrent()
        assertNull(vm.offlineSince.value)
    }
}
