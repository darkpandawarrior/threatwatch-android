package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import io.github.darkpandawarrior.threatwatch.core.domain.CardSample
import io.github.darkpandawarrior.threatwatch.core.domain.insight.EstimatePlan
import io.github.darkpandawarrior.threatwatch.core.domain.insight.LeftOut
import io.github.darkpandawarrior.threatwatch.core.domain.insight.WatchSeed
import io.github.darkpandawarrior.threatwatch.core.domain.insight.encode
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.CadenceKind
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.FilterOption
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.testing.MainDispatcherRule
import io.github.darkpandawarrior.threatwatch.core.testing.subscription
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class EditorPrefillAndEstimateTest {
    @get:Rule val main = MainDispatcherRule()

    private val repo = FakeSubscriptionRepository()
    private val news = FakeNewsRepository()
    private val insights = FakeInsightRepository()
    private val clock = Clock.fixed(Instant.parse("2026-12-22T12:00:00.500Z"), ZoneOffset.UTC)

    private val seed =
        WatchSeed(
            name = "Ransomware Activity, Qilin",
            filters = mapOf("categories" to listOf("ransomware_activity"), "actors" to listOf("Qilin")),
            labels = mapOf("ransomware_activity" to "Ransomware Activity"),
        )

    private fun handle(vararg args: Pair<String, Any?>) = SavedStateHandle(mapOf(*args))

    private fun prefilled(
        watch: WatchSeed = seed,
        vararg leftOut: String,
    ) = handle(SubscriptionEditorRoute.Args.PREFILL to watch.encode(), SubscriptionEditorRoute.Args.LEFT_OUT to arrayOf(*leftOut))

    private fun viewModel(handle: SavedStateHandle = handle()) =
        SubscriptionEditorViewModel(repo, news, handle, FakeMinuteTicker(), insights, clock)

    private fun SavedStateHandle.copy() = SavedStateHandle(keys().associateWith { get<Any>(it) })

    private fun TestScope.ui(vm: SubscriptionEditorViewModel): EditorUiState {
        runCurrent()
        return vm.ui.value
    }

    private fun TestScope.settled(vm: SubscriptionEditorViewModel): EstimateState {
        advanceTimeBy(SubscriptionEditorViewModel.ESTIMATE_DEBOUNCE_MS + 1)
        runCurrent()
        return vm.estimate.value
    }

    private fun cards(vararg published: String) =
        published.mapIndexed { i, at -> StoryCard("k$i", "Story $i", "glance", Instant.parse(at), "Ransomware", 3) }

    private fun SubscriptionEditorViewModel.pickSector() = onToggleOption(FilterField.TargetSectors, FilterOption("Healthcare", "Healthcare"))

    // ---- prefill ---------------------------------------------------------------------------------------------

    @Test
    fun `a list's filters fill the new editor, with names for the keys, and nothing is saved`() =
        runTest {
            val vm = viewModel(prefilled(seed, "Published", "Tlp", "NoSuchPart"))
            val ui = ui(vm)
            assertEquals("Ransomware Activity, Qilin", ui.draft.name)
            assertEquals(listOf("ransomware_activity"), ui.draft.selected(FilterField.Categories))
            assertEquals("Ransomware Activity", ui.draft.labelOf(FilterField.Categories, "ransomware_activity"))
            assertEquals(listOf("Qilin"), ui.draft.selected(FilterField.Actors))
            assertEquals(CadenceKind.Daily.name, ui.draft.kind)
            assertEquals(listOf(LeftOut.Published, LeftOut.Tlp), ui.leftOut)
            assertTrue(ui.canSave)
            assertFalse(ui.isDirty, "what was filled in is where the editor starts")
            assertTrue(repo.createCalls.isEmpty())
        }

    @Test
    fun `an edit to a filled in draft wins over the prefill after process death`() =
        runTest {
            val saved = prefilled()
            viewModel(saved).onNameChange("Mine")
            runCurrent()

            val restored = ui(viewModel(saved.copy()))
            assertEquals("Mine", restored.draft.name)
            assertTrue(restored.isDirty, "still different from what it opened with")
        }

    @Test
    fun `a prefill that does not read leaves the empty editor`() =
        runTest {
            val ui = ui(viewModel(handle(SubscriptionEditorRoute.Args.PREFILL to "not json")))
            assertEquals("", ui.draft.name)
            assertTrue(ui.draft.filters.isEmpty())
        }

    @Test
    fun `malware the server does not offer is flagged while it is selected`() =
        runTest {
            news.filterResult = { _, prefix -> Outcome.Success(listOf(FilterOption("$prefix 3.0", "$prefix 3.0"))) }
            val vm = viewModel(prefilled(WatchSeed("LockBit", mapOf("ransomware_families" to listOf("LockBit")))))
            assertTrue(ui(vm).unlistedName)
            vm.onRemoveValue(FilterField.RansomwareFamilies, "LockBit")
            assertFalse(ui(vm).unlistedName)
        }

    @Test
    fun `listed malware is not flagged`() =
        runTest {
            news.filterResult = { _, prefix -> Outcome.Success(listOf(FilterOption(prefix, prefix))) }
            assertFalse(ui(viewModel(prefilled(WatchSeed("Akira", mapOf("ransomware_families" to listOf("Akira")))))).unlistedName)
        }

    // ---- leaving ---------------------------------------------------------------------------------------------

    @Test
    fun `a draft is dirty only while it differs from where it started`() =
        runTest {
            val vm = viewModel()
            assertFalse(ui(vm).isDirty)
            vm.onNameChange("x")
            assertTrue(ui(vm).isDirty)
            vm.onNameChange("")
            assertFalse(ui(vm).isDirty)
        }

    @Test
    fun `editing is dirty only after a change, and saving it says saved`() =
        runTest {
            repo.getResult = { Outcome.Success(subscription("s1", "Original")) }
            val vm = viewModel(handle(SubscriptionEditorRoute.Args.ID to "s1"))
            assertFalse(ui(vm).isDirty)
            vm.onNameChange("Renamed")
            assertTrue(ui(vm).isDirty)
            vm.events.test {
                vm.save()
                assertEquals(EditorEvent.Saved, awaitItem())
            }
        }

    @Test
    fun `a new subscription says which one was created`() =
        runTest {
            val vm = viewModel(prefilled())
            vm.events.test {
                vm.save()
                assertEquals(EditorEvent.Created("created"), awaitItem())
            }
        }

    // ---- estimate --------------------------------------------------------------------------------------------

    @Test
    fun `no filter asks nothing`() =
        runTest {
            val vm = viewModel()
            assertEquals(EstimateState.NoFilter, settled(vm))
            assertTrue(insights.calls.isEmpty())
        }

    @Test
    fun `the last daily checks are replayed over one request`() =
        runTest {
            insights.result = {
                Outcome.Success(
                    CardSample(
                        cards("2026-12-15T03:30:00Z", "2026-12-16T03:29:59Z", "2026-12-16T03:30:00Z", "2026-12-22T03:30:00Z"),
                        4,
                    ),
                )
            }
            val vm = viewModel()
            vm.onTimezoneChange("Asia/Kolkata")
            vm.pickSector()
            val ready = assertIs<EstimateState.Ready>(settled(vm))

            assertEquals(1, insights.calls.size, "one request after the changes settle")
            assertEquals(Instant.parse("2026-12-15T03:30:00Z"), insights.calls.single().from)
            assertEquals(Instant.parse("2026-12-22T03:30:00Z"), insights.calls.single().to)
            // The story on the last check belongs to the window still open.
            assertEquals(EstimateLine.Sent(CadenceKind.Daily, checks = 7, alerts = 2, stories = 3, largest = 2), ready.line)
        }

    @Test
    fun `the name sends nothing, the schedule and the filters ask again`() =
        runTest {
            val vm = viewModel()
            vm.pickSector()
            settled(vm)
            vm.onNameChange("A name")
            settled(vm)
            assertEquals(1, insights.calls.size)

            vm.onKindChange(CadenceKind.Weekly)
            settled(vm)
            assertEquals(2, insights.calls.size)

            vm.onToggleOption(FilterField.Actors, FilterOption("Qilin", "Qilin"))
            settled(vm)
            assertEquals(3, insights.calls.size)
            assertEquals(listOf("Qilin"), insights.calls.last().filters[FilterField.Actors])
        }

    @Test
    fun `a slow old answer never replaces a newer one`() =
        runTest {
            insights.result = { call ->
                val old = call.filters[FilterField.Actors].isEmpty()
                delay(if (old) 10_000 else 0)
                Outcome.Success(CardSample(emptyList(), if (old) 60 else 0))
            }
            val vm = viewModel()
            vm.pickSector()
            settled(vm)
            vm.onToggleOption(FilterField.Actors, FilterOption("Qilin", "Qilin"))
            settled(vm)
            advanceUntilIdle()
            assertEquals(EstimateLine.Nothing(Span(7)), assertIs<EstimateState.Ready>(vm.estimate.value).line)
        }

    @Test
    fun `a failed estimate fails alone, and retry asks again`() =
        runTest {
            insights.result = { Outcome.Failure(DataError.Network.Server(500)) }
            val vm = viewModel()
            vm.onNameChange("Watch")
            vm.pickSector()
            assertEquals(EstimateState.Failed, settled(vm))
            assertTrue(ui(vm).canSave)

            insights.result = { Outcome.Success(CardSample(emptyList(), 0)) }
            vm.onRetryEstimate()
            assertIs<EstimateState.Ready>(settled(vm))
            assertEquals(2, insights.calls.size)
        }

    @Test
    fun `a paused subscription is still estimated and says it is paused`() =
        runTest {
            repo.getResult = { Outcome.Success(subscription("s1", isPaused = true)) }
            val vm = viewModel(handle(SubscriptionEditorRoute.Args.ID to "s1"))
            assertIs<EstimateState.Ready>(settled(vm))
            assertTrue(ui(vm).isPaused)
        }

    // ---- the sentence ----------------------------------------------------------------------------------------

    private val plain = EstimatePlan(Instant.EPOCH, Instant.EPOCH, boundaries = null)
    private val time = LocalTime.of(9, 0)

    private fun line(
        cadence: Cadence?,
        count: Int,
        plan: EstimatePlan = plain,
    ) = estimateLine(cadence, plan, CardSample(emptyList(), count))

    @Test
    fun `each kind of schedule gets its own sentence and real span`() {
        assertEquals(EstimateLine.Realtime(15, Span(7)), line(Cadence.Realtime, 15))
        assertEquals(EstimateLine.Matched(31, Span(30)), line(Cadence.Monthly(time, 1), 31))
        assertEquals(EstimateLine.Matched(31, Span(30)), line(Cadence.Yearly(time, 1, Month.MAY), 31))
        assertEquals(EstimateLine.Matched(15, Span(7)), line(null, 15))
        assertEquals(EstimateLine.Nothing(Span(4, weeks = true)), line(Cadence.Weekly(time, DayOfWeek.MONDAY), 0))
    }

    @Test
    fun `more than one sample holds gives no per alert figure`() {
        val plan = EstimatePlan(Instant.EPOCH, Instant.EPOCH, listOf(Instant.EPOCH, Instant.parse("2026-12-22T00:00:00Z")))
        assertEquals(EstimateLine.TooMany(Span(7)), line(Cadence.Daily(time), 51, plan))
    }

    @Test
    fun `an edit keeps its own zone`() =
        runTest {
            repo.getResult = { Outcome.Success(subscription("s1", cadence = Cadence.Daily(time), timezone = ZoneId.of("Asia/Kolkata"))) }
            viewModel(handle(SubscriptionEditorRoute.Args.ID to "s1")).also { settled(it) }
            assertEquals(Instant.parse("2026-12-22T03:30:00Z"), insights.calls.single().to)
            assertEquals(SubscriptionFilters().with(FilterField.Categories, listOf("ransomware")), insights.calls.single().filters)
        }
}
