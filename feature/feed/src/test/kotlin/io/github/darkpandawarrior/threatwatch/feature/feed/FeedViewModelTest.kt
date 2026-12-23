package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import io.github.darkpandawarrior.threatwatch.core.domain.FeedFreshness
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.Confidence
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.FilterOption
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Section
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.testing.FakeFeedCacheStatus
import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeLiveCheck
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.MainDispatcherRule
import io.github.darkpandawarrior.threatwatch.core.testing.card
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.TimeZone
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class FeedViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val repo = FakeNewsRepository()
    private val cache = FakeFeedCacheStatus()

    private val live = FakeLiveCheck()

    private val insights = FakeInsightRepository()
    private var time = Instant.parse("2026-12-22T12:00:00Z")
    private val clock =
        object : Clock() {
            override fun instant() = time

            override fun getZone(): ZoneId = ZoneOffset.UTC

            override fun withZone(zone: ZoneId): Clock = this
        }

    private fun subscription(
        id: String,
        nextFireAt: Instant?,
        paused: Boolean = false,
    ) = Subscription(id, id, SubscriptionFilters(), Cadence.Realtime, ZoneOffset.UTC, nextFireAt, paused, time, time)

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle()) = FeedViewModel(repo, cache, saved, live, insights, clock)

    private val zone = TimeZone.getDefault()

    @After
    fun restoreZone() = TimeZone.setDefault(zone)

    private fun at(
        key: String,
        time: String,
    ) = card(key).copy(publishedAt = Instant.parse(time))

    /** Two stories late on the 21st UTC and one on the 19th. */
    private val threeStories = listOf(at("a", "2026-12-21T20:00:00Z"), at("b", "2026-12-21T10:00:00Z"), at("c", "2026-12-19T10:00:00Z"))

    private val day21 = LocalDate.of(2026, 12, 21)
    private val day22 = LocalDate.of(2026, 12, 22)
    private val day19 = LocalDate.of(2026, 12, 19)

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
    fun `words from the Ask bar and the filters they replace make one request`() = runTest {
        val model = viewModel(SavedStateHandle(mapOf("query" to "lockbit")))
        PagingCollector(backgroundScope, main.testDispatcher).collect(model.feed)
        model.onFiltersChange(FeedFilters(ransomware = true))
        advanceUntilIdle()
        val before = repo.feedCalls.size

        model.onAsked(AskedFeed(FeedQuery(text = "qilin")))
        advanceUntilIdle()

        assertEquals(listOf(FeedQuery(text = "qilin")), repo.feedCalls.drop(before))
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

    private fun rowKeys(screen: PagingCollector) = screen.rows.map { it.key }

    @Test
    fun `stories are headed by the day they were published in the user's time zone`() = runTest {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata")) // 20:00 UTC is already the 22nd there
        repo.feedStories = { threeStories }
        val screen = PagingCollector(backgroundScope, main.testDispatcher)
        screen.collect(viewModel().feed)
        runCurrent()

        assertEquals(listOf("day:2026-12-22", "a", "day:2026-12-21", "b", "day:2026-12-19", "c"), rowKeys(screen))
        assertEquals(listOf(day22, day22, day21, day21, day19, day19), screen.rows.map { it.day })
    }

    @Test
    fun `a day that comes round again gets a second heading with a key of its own`() = runTest {
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.UTC))
        // The API promises no order, and a lazy list fails on a repeated key.
        repo.feedStories = { listOf(threeStories[1], threeStories[2], threeStories[0]) }
        val screen = PagingCollector(backgroundScope, main.testDispatcher)
        screen.collect(viewModel().feed)
        runCurrent()

        assertEquals(listOf("day:2026-12-21", "b", "day:2026-12-19", "c", "day:2026-12-21:a", "a"), rowKeys(screen))
    }

    @Test
    fun `collapsing a day hides its stories, keeps its heading and asks the server nothing`() = runTest {
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.UTC))
        repo.feedStories = { threeStories }
        val vm = viewModel()
        val screen = PagingCollector(backgroundScope, main.testDispatcher)
        screen.collect(vm.feed)
        runCurrent()

        vm.onToggleDay(day21)
        runCurrent()
        assertEquals(listOf("day:2026-12-21", "day:2026-12-19", "c"), rowKeys(screen))
        assertEquals(1, repo.feedCalls.size, "folding a day is not a new query")

        vm.onToggleDay(day21)
        runCurrent()
        assertEquals(listOf("a", "b", "c"), screen.keys)
    }

    @Test
    fun `filters join the search and section in one query and apply at once`() = runTest {
        val vm = viewModel()
        val screen = PagingCollector(backgroundScope, main.testDispatcher)
        screen.collect(vm.feed)
        vm.onSectionSelected("ransomware")
        vm.onQueryChange("qilin")
        advanceTimeBy(310)
        runCurrent()

        val filters = FeedFilters(ransomware = true, confidence = setOf(Confidence.High))
        vm.onFiltersChange(filters)
        runCurrent() // no virtual time passes: a tap is not debounced
        assertEquals(FeedQuery("ransomware", "qilin", filters), repo.feedCalls.last())

        vm.onFiltersChange(FeedFilters())
        runCurrent()
        assertEquals(FeedQuery("ransomware", "qilin"), repo.feedCalls.last())
    }

    @Test
    fun `a slow answer for old filters never replaces the newer one`() = runTest {
        repo.feedDelayMs = { if (it.filters.ransomware == true) 1_000 else 10 }
        repo.feedStories = { listOf(card(it.filters.ransomware.toString())) }
        val vm = viewModel()
        val screen = PagingCollector(backgroundScope, main.testDispatcher)
        screen.collect(vm.feed)
        advanceTimeBy(20)

        vm.onFiltersChange(FeedFilters(ransomware = true))
        advanceTimeBy(100)
        vm.onFiltersChange(FeedFilters(ransomware = false))
        advanceTimeBy(5_000)
        runCurrent()

        assertEquals(listOf("false"), screen.keys)
        assertTrue(repo.feedCompleted.none { it.filters.ransomware == true }, "the slow query was cancelled")
    }

    @Test
    fun `the banner hides for a filtered list`() = runTest {
        val vm = viewModel()
        vm.offlineSince.onEach { }.launchIn(backgroundScope)
        cache.state.value = FeedFreshness.Offline(Instant.parse("2026-12-22T14:05:00Z"))
        runCurrent()

        vm.onFiltersChange(FeedFilters(ransomware = true))
        runCurrent()
        assertNull(vm.offlineSince.value)

        vm.onFiltersChange(FeedFilters())
        runCurrent()
        assertEquals(Instant.parse("2026-12-22T14:05:00Z"), vm.offlineSince.value)
    }

    @Test
    fun `the picker debounces typing, drops a slow old answer and retries a failure`() = runTest {
        repo.filterDelayMs = { _, text -> if (text == "a") 1_000 else 10 }
        repo.filterResult = { _, text -> Outcome.Success(listOf(FilterOption(text, text))) }
        val vm = viewModel()
        vm.pickerOptions.onEach { }.launchIn(backgroundScope)
        runCurrent()
        assertTrue(repo.filterCalls.isEmpty(), "a closed picker looks nothing up")

        vm.onPicker(PickerEvent.Open(FilterField.Actors))
        advanceTimeBy(20)
        assertEquals(listOf(FilterField.Actors to ""), repo.filterCalls)

        vm.onPicker(PickerEvent.Query("a"))
        advanceTimeBy(310)
        vm.onPicker(PickerEvent.Query("ab"))
        advanceTimeBy(5_000)
        assertEquals(PickerState.Ready(FilterField.Actors, listOf(FilterOption("ab", "ab"))), vm.pickerOptions.value)
        assertTrue((FilterField.Actors to "a") !in repo.filterCompleted, "the slow lookup was cancelled")

        // The next field starts from an empty box, never with the last one's text.
        vm.onPicker(PickerEvent.Close)
        vm.onPicker(PickerEvent.Open(FilterField.Tools))
        advanceTimeBy(500)
        assertEquals(FilterField.Tools to "", repo.filterCalls.last())
        assertEquals("", vm.pickerQuery.value)

        repo.filterResult = { _, _ -> Outcome.Failure(DataError.Network.NoConnection) }
        vm.onPicker(PickerEvent.Query("x"))
        advanceTimeBy(500)
        assertEquals(PickerState.Failed(DataError.Network.NoConnection), vm.pickerOptions.value)
        repo.filterResult = { _, _ -> Outcome.Success(emptyList()) }
        vm.onPicker(PickerEvent.Retry)
        advanceTimeBy(500)
        assertEquals(PickerState.Ready(FilterField.Tools, emptyList()), vm.pickerOptions.value)
    }

    @Test
    fun `new stories are counted only on the plain feed`() = runTest {
        val vm = viewModel()
        backgroundScope.launch { vm.newCount.collect {} }
        live.found("a", "b")
        runCurrent()
        assertEquals(2, vm.newCount.value)

        vm.onSectionSelected("ransomware_activity")
        runCurrent()
        assertEquals(0, vm.newCount.value)

        vm.onSectionSelected(null)
        vm.onShowNew()
        runCurrent()
        assertEquals(1, live.shown)
        assertEquals(0, vm.newCount.value)
    }

    @Test
    fun `the next alert is the soonest one still to come from a subscription that is on`() =
        runTest {
            insights.subscriptions = {
                Outcome.Success(
                    listOf(
                        subscription("later", time.plusSeconds(7_200)),
                        subscription("soon", time.plusSeconds(600)),
                        subscription("asleep", time.plusSeconds(60), paused = true),
                        subscription("past", time.minusSeconds(60)),
                        subscription("realtime", null),
                    ),
                )
            }
            viewModel().nextAlertAt.test {
                var next = awaitItem()
                if (next == null) next = awaitItem()
                assertEquals(time.plusSeconds(600), next)
            }
        }

    @Test
    fun `the next alert is read again after a check finds something and dropped when it cannot be read`() =
        runTest {
            insights.subscriptions = { Outcome.Success(listOf(subscription("soon", time.plusSeconds(600)))) }
            viewModel().nextAlertAt.test {
                var next = awaitItem()
                if (next == null) next = awaitItem()
                insights.subscriptions = { Outcome.Failure(DataError.Network.NoConnection) }
                live.found("new")
                assertEquals(null, awaitItem())
            }
        }

    @Test
    fun `when the next alert's time passes the one after it is shown`() =
        runTest {
            val first = time.plusSeconds(600)
            val second = time.plusSeconds(1_800)
            insights.subscriptions = { Outcome.Success(listOf(subscription("a", first), subscription("b", second))) }
            viewModel().nextAlertAt.test {
                var next = awaitItem()
                if (next == null) next = awaitItem()
                assertEquals(first, next)
                time = first
                assertEquals(second, awaitItem())
            }
        }

    @Test
    fun `a passed alert the server has not moved on yet is asked for again`() =
        runTest {
            val first = time.plusSeconds(600)
            val following = first.plusSeconds(86_400)
            var answer = first
            insights.subscriptions = { Outcome.Success(listOf(subscription("daily", answer))) }
            viewModel().nextAlertAt.test {
                var next = awaitItem()
                if (next == null) next = awaitItem()
                assertEquals(first, next)
                time = first
                assertEquals(null, awaitItem())
                answer = following
                assertEquals(following, awaitItem())
            }
        }

    @Test
    fun `the list says when it was loaded`() =
        runTest {
            val model = viewModel()
            assertEquals(null, model.loadedAt.value)
            backgroundScope.launch { model.feed.collect {} }
            advanceUntilIdle()
            assertEquals(time, model.loadedAt.value)

            time = time.plusSeconds(300)
            model.onSectionSelected("ransomware_activity")
            advanceUntilIdle()
            assertEquals(time, model.loadedAt.value)
        }
}
