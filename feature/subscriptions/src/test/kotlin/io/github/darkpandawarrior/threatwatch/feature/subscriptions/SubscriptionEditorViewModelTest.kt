package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import io.github.darkpandawarrior.threatwatch.core.domain.DraftError
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionDraft
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionPatch
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.CadenceKind
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.FilterOption
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.testing.MainDispatcherRule
import io.github.darkpandawarrior.threatwatch.core.testing.subscription
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SubscriptionEditorViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val repo = FakeSubscriptionRepository()
    private val news = FakeNewsRepository()
    private val insights = FakeInsightRepository()
    private val clock = Clock.fixed(Instant.parse("2026-12-22T12:00:00.500Z"), ZoneOffset.UTC)

    private fun newHandle(id: String? = null) = SavedStateHandle(if (id == null) emptyMap() else mapOf(SubscriptionEditorRoute.Args.ID to id))

    private fun viewModel(
        id: String? = null,
        handle: SavedStateHandle = newHandle(id),
    ) = SubscriptionEditorViewModel(repo, news, handle, FakeMinuteTicker(), insights, clock)

    /** The ViewModel's UI state after its coroutines caught up with the edits just made. */
    private fun TestScope.state(vm: SubscriptionEditorViewModel): EditorUiState {
        runCurrent()
        return vm.ui.value
    }

    private val ransomware = FilterOption("ransomware", "Ransomware")

    /** A create-mode editor that is valid: named, one category, daily 09:00. */
    private fun SubscriptionEditorViewModel.fill() {
        onNameChange("My watch")
        onToggleOption(FilterField.Categories, ransomware)
    }

    private fun original(
        name: String = "Original",
        isPaused: Boolean = false,
    ) = subscription(
        "s1",
        name = name,
        isPaused = isPaused,
        cadence = Cadence.Weekly(LocalTime.of(8, 30), DayOfWeek.MONDAY),
        timezone = ZoneId.of("Asia/Kolkata"),
    )

    @Test
    fun `a time with seconds is neither a change nor rewritten by another edit`() =
        runTest {
            repo.getResult = { Outcome.Success(original().copy(cadence = Cadence.Daily(LocalTime.of(9, 0, 30)))) }
            val vm = viewModel("s1")
            assertFalse(state(vm).canSave, "nothing was touched")

            vm.onNameChange("Renamed")
            state(vm)
            vm.save()
            runCurrent()

            val patch = repo.updateCalls.single().second
            assertEquals("Renamed", patch.name)
            assertNull(patch.cadence)
        }

    // ---- create seed and cadence kinds -------------------------------------------------------------------

    @Test
    fun `a new subscription starts daily at nine in the phone's zone`() =
        runTest {
            val ui = viewModel().ui.value
            assertEquals(ZoneId.systemDefault().id, ui.draft.timezone)
            assertEquals(CadenceKind.Daily.name, ui.draft.kind)
            assertEquals("09:00", ui.draft.time)
            assertTrue(ui.errors.isEmpty(), "nothing is judged before the first touch")
            assertTrue(!ui.canSave)
        }

    @Test
    fun `switching kind keeps what withKind keeps, drops the rest and fills only what the kind needs`() =
        runTest {
            val vm = viewModel()
            vm.onKindChange(CadenceKind.Weekly)
            vm.onTimeChange(LocalTime.of(8, 30))
            vm.onDayOfWeekChange(DayOfWeek.FRIDAY)
            val weekly = state(vm).draft.toDomain()

            vm.onKindChange(CadenceKind.Monthly)
            val monthly = state(vm).draft.toDomain()
            assertEquals(weekly.withKind(CadenceKind.Monthly).time, monthly.time, "the time carries across")
            assertNull(monthly.dayOfWeek, "the weekday does not")
            assertEquals(1, monthly.dayOfMonth, "the missing day of month starts at 1")

            vm.onKindChange(CadenceKind.Hourly)
            val hourly = state(vm).draft.toDomain()
            assertNull(hourly.time)
            assertNull(hourly.dayOfMonth)
            assertEquals(0, hourly.minute)

            vm.onKindChange(CadenceKind.Realtime)
            val realtime = state(vm).draft.toDomain()
            assertEquals(CadenceKind.Realtime, realtime.cadenceKind)
            assertNull(realtime.minute)
            assertEquals(Cadence.Realtime, realtime.toCadence())
        }

    // ---- type-ahead --------------------------------------------------------------------------------------

    private fun TestScope.collectOptions(
        vm: SubscriptionEditorViewModel,
        field: FilterField,
    ): kotlinx.coroutines.flow.StateFlow<OptionsState> {
        val state = vm.options.getValue(field)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { state.collect { } }
        runCurrent()
        return state
    }

    @Test
    fun `keystrokes inside the debounce window cost one lookup`() =
        runTest {
            val vm = viewModel()
            collectOptions(vm, FilterField.Actors)
            news.filterCalls.clear()
            vm.onQueryChange(FilterField.Actors, "q")
            advanceTimeBy(100)
            vm.onQueryChange(FilterField.Actors, "qi")
            advanceTimeBy(100)
            vm.onQueryChange(FilterField.Actors, "qil")
            advanceTimeBy(SubscriptionEditorViewModel.TYPE_AHEAD_DEBOUNCE_MS + 1)
            runCurrent()
            assertEquals(listOf(FilterField.Actors to "qil"), news.filterCalls)
        }

    @Test
    fun `a slow answer to an old query never replaces the answer to the newer one`() =
        runTest {
            news.filterDelayMs = { _, q -> if (q == "a") 1_000 else 0 }
            news.filterResult = { _, q -> Outcome.Success(listOf(FilterOption(q, q.uppercase()))) }
            val vm = viewModel()
            val state = collectOptions(vm, FilterField.Actors)

            vm.onQueryChange(FilterField.Actors, "a")
            advanceTimeBy(SubscriptionEditorViewModel.TYPE_AHEAD_DEBOUNCE_MS + 1)
            runCurrent() // the lookup for "a" is now in flight and slow
            vm.onQueryChange(FilterField.Actors, "ab")
            advanceTimeBy(SubscriptionEditorViewModel.TYPE_AHEAD_DEBOUNCE_MS + 1)
            runCurrent() // "ab" answers at once

            val expected = OptionsState.Ready("ab", listOf(FilterOption("ab", "AB")))
            assertEquals(expected, state.value)
            advanceTimeBy(5_000)
            runCurrent()
            assertEquals(expected, state.value, "the old answer must not land late")
            assertTrue(FilterField.Actors to "a" !in news.filterCompleted, "the old lookup was cancelled, not just ignored")
        }

    @Test
    fun `a failed lookup is that field's own state and its retry runs only that lookup`() =
        runTest {
            news.filterResult = { field, _ -> if (field == FilterField.Vendors) Outcome.Failure(DataError.Network.Timeout) else Outcome.Success(emptyList()) }
            val vm = viewModel()
            collectOptions(vm, FilterField.Vendors)
            val tools = collectOptions(vm, FilterField.Tools)
            assertEquals(OptionsState.Failed(DataError.Network.Timeout), vm.options.getValue(FilterField.Vendors).value)
            assertIs<OptionsState.Ready>(tools.value, "the other field is untouched")

            news.filterResult = { _, _ -> Outcome.Success(listOf(FilterOption("v", "V"))) }
            vm.onRetryOptions(FilterField.Vendors)
            runCurrent()
            assertEquals(OptionsState.Ready("", listOf(FilterOption("v", "V"))), vm.options.getValue(FilterField.Vendors).value)
            assertEquals(1, news.filterCalls.count { it.first == FilterField.Tools }, "tools was not looked up again")
        }

    @Test
    fun `a chosen option is sent by value and shown by label, and the label survives the draft round trip`() =
        runTest {
            val handle = newHandle()
            val vm = viewModel(handle = handle)
            vm.onToggleOption(FilterField.Actors, FilterOption("qilin", "Qilin Group"))
            val draft = state(vm).draft
            assertEquals(listOf("qilin"), draft.selected(FilterField.Actors))
            assertEquals("Qilin Group", draft.labelOf(FilterField.Actors, "qilin"))
            assertEquals(listOf("qilin"), draft.toDomain().filters[FilterField.Actors])

            val restored = viewModel(handle = handle).ui.value.draft
            assertEquals("Qilin Group", restored.labelOf(FilterField.Actors, "qilin"))

            vm.onRemoveValue(FilterField.Actors, "qilin")
            assertTrue(state(vm).draft.selected(FilterField.Actors).isEmpty())
            assertEquals("qilin", state(vm).draft.labelOf(FilterField.Actors, "qilin"), "no label kept for a removed value")
        }

    // ---- process death -----------------------------------------------------------------------------------

    @Test
    fun `a restored draft survives and a late get never overwrites it`() =
        runTest {
            repo.getResult = { Outcome.Success(original()) }
            val handle = newHandle("s1")
            val first = viewModel("s1", handle)
            runCurrent()
            first.onNameChange("Edited by hand")

            // The process dies; a new ViewModel is built from the same handle while get() is still in flight.
            val gate = CompletableDeferred<Unit>().also { repo.gates["get"] = it }
            val second = viewModel("s1", handle)
            runCurrent()
            assertEquals("Edited by hand", state(second).draft.name)
            assertEquals(EditorLoad.Loading, state(second).load, "edit mode shows a skeleton until the original is here")

            gate.complete(Unit)
            runCurrent()
            assertEquals("Edited by hand", state(second).draft.name, "the late original must not win")
            assertEquals(EditorLoad.Ready, state(second).load)
        }

    @Test
    fun `edit mode seeds the form from the original when there is no draft`() =
        runTest {
            repo.getResult = { Outcome.Success(original()) }
            val vm = viewModel("s1")
            runCurrent()
            val draft = state(vm).draft
            assertEquals("Original", draft.name)
            assertEquals(CadenceKind.Weekly.name, draft.kind)
            assertEquals("Asia/Kolkata", draft.timezone)
            assertTrue(!state(vm).canSave, "nothing changed yet")
        }

    @Test
    fun `a failed original shows an error and retry loads it again`() =
        runTest {
            repo.getResult = { Outcome.Failure(DataError.Network.Timeout) }
            val vm = viewModel("s1")
            runCurrent()
            assertEquals(EditorLoad.Failed(DataError.Network.Timeout), state(vm).load)
            repo.getResult = { Outcome.Success(original()) }
            vm.loadOriginal()
            runCurrent()
            assertEquals(EditorLoad.Ready, state(vm).load)
            assertEquals(2, repo.getCalls.size)
        }

    // ---- save: PATCH only what changed -------------------------------------------------------------------

    @Test
    fun `changing only the name sends a patch with only the name`() =
        runTest {
            repo.getResult = { Outcome.Success(original()) }
            val vm = viewModel("s1")
            runCurrent()
            vm.onNameChange("Renamed")
            assertTrue(state(vm).canSave)
            vm.save()
            runCurrent()
            assertEquals(listOf("s1" to SubscriptionPatch(name = "Renamed")), repo.updateCalls)
        }

    @Test
    fun `reverting the change leaves nothing to save and sends no request`() =
        runTest {
            repo.getResult = { Outcome.Success(original()) }
            val vm = viewModel("s1")
            runCurrent()
            vm.onNameChange("Renamed")
            vm.onNameChange("Original")
            assertTrue(!state(vm).canSave)
            vm.events.test {
                vm.save()
                runCurrent()
                assertEquals(EditorEvent.Saved, awaitItem(), "an empty patch just closes")
            }
            assertTrue(repo.updateCalls.isEmpty())
        }

    @Test
    fun `is_paused is never in an editor patch, even when the original is paused or changed underneath`() =
        runTest {
            // Paused original, name edited: the patch must not touch the flag.
            repo.getResult = { Outcome.Success(original(isPaused = true)) }
            val vm = viewModel("s1")
            runCurrent()
            vm.onNameChange("Renamed")
            vm.save()
            runCurrent()
            assertNull(repo.updateCalls.single().second.isPaused)

            // A draft restored after the editor was recreated has no idea about the flag; the original now says paused.
            repo.updateCalls.clear()
            repo.getResult = { Outcome.Success(original(isPaused = false)) }
            val handle = newHandle("s1")
            viewModel("s1", handle).also { runCurrent() }.onNameChange("Renamed again")
            repo.getResult = { Outcome.Success(original(isPaused = true)) }
            val restored = viewModel("s1", handle)
            runCurrent()
            restored.save()
            runCurrent()
            assertNull(repo.updateCalls.single().second.isPaused)
            assertEquals("Renamed again", repo.updateCalls.single().second.name)
        }

    // ---- validation, server errors, create -----------------------------------------------------------------

    @Test
    fun `errors appear after the first touch, not on open`() =
        runTest {
            val vm = viewModel()
            assertTrue(state(vm).errors.isEmpty())
            vm.onNameChange("x")
            vm.onNameChange("")
            val errors = state(vm).errors
            assertEquals(FieldError.Rule(DraftError.NameBlank), errors[EditorField.Name])
            assertTrue(EditorField.Filters !in errors, "the filters field was not touched")
        }

    @Test
    fun `a server validation error lands on its field and clears when the field is edited`() =
        runTest {
            repo.createResult = { Outcome.Failure(DataError.Validation("name", "Name already used")) }
            val vm = viewModel()
            vm.fill()
            vm.save()
            runCurrent()
            assertEquals(FieldError.Server("Name already used"), state(vm).errors[EditorField.Name])
            vm.onNameChange("Another")
            assertTrue(EditorField.Name !in state(vm).errors)
        }

    @Test
    fun `a server error for a field the form does not have becomes an event`() =
        runTest {
            val error = DataError.Validation("surprise", "Nope")
            repo.createResult = { Outcome.Failure(error) }
            val vm = viewModel()
            vm.fill()
            vm.events.test {
                vm.save()
                runCurrent()
                assertEquals(EditorEvent.Failed(error), awaitItem())
            }
            assertTrue(state(vm).errors.isEmpty())
        }

    @Test
    fun `create sends the draft once even if save is tapped twice, then closes`() =
        runTest {
            val gate = CompletableDeferred<Unit>().also { repo.gates["create"] = it }
            val vm = viewModel()
            vm.fill()
            vm.events.test {
                vm.save()
                runCurrent()
                vm.save()
                runCurrent()
                assertEquals(1, repo.createCalls.size)
                assertTrue(state(vm).saving)
                gate.complete(Unit)
                runCurrent()
                assertEquals(EditorEvent.Created("created"), awaitItem())
            }
            val sent: SubscriptionDraft = repo.createCalls.single()
            assertEquals("My watch", sent.name)
            assertEquals(listOf("ransomware"), sent.filters[FilterField.Categories])
            assertEquals(CadenceKind.Daily, sent.cadenceKind)
            assertEquals(LocalTime.of(9, 0), sent.time)
        }

    @Test
    fun `the server's words reach the part of the form that every wire field belongs to`() =
        runTest {
            val cadence = listOf("cadence", "cadence_minute", "cadence_time", "cadence_day_of_week", "cadence_day_of_month", "cadence_month")
            val expected =
                cadence.associateWith { EditorField.Cadence } +
                    FilterField.entries.associate { it.wireName to EditorField.Filters } +
                    mapOf("filters" to EditorField.Filters, "name" to EditorField.Name, "timezone" to EditorField.Timezone)
            for ((wire, field) in expected) {
                repo.createResult = { Outcome.Failure(DataError.Validation(wire, "server says no to $wire")) }
                val vm = viewModel()
                vm.fill()
                state(vm)

                vm.save()

                assertEquals(FieldError.Server("server says no to $wire"), state(vm).errors[field], wire)
            }
        }


    @Test
    fun `an untouched form takes the newer server copy after process death`() =
        runTest {
            val handle = newHandle("s1")
            repo.getResult = { Outcome.Success(original("Before")) }
            val first = viewModel("s1", handle)
            state(first)

            // Changed elsewhere while the process was dead.
            repo.getResult = { Outcome.Success(original("Renamed elsewhere")) }
            val restored = viewModel("s1", SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) }))
            val ui = state(restored)

            assertEquals("Renamed elsewhere", ui.draft.name)
            assertFalse(ui.canSave, "there is nothing to send back")
            assertFalse(ui.isDirty)
        }

    /** What the process leaves behind: a copy of the handle's values, read by a new ViewModel. */
    private fun SavedStateHandle.afterDeath() = SavedStateHandle(keys().associateWith { get<Any>(it) })

    @Test
    fun `a restored edit sends only what the reader changed, not what changed on the server meanwhile`() =
        runTest {
            val handle = newHandle("s1")
            val daily = original().copy(cadence = Cadence.Daily(LocalTime.of(9, 0)))
            repo.getResult = { Outcome.Success(daily) }
            viewModel("s1", handle).also { runCurrent() }.onNameChange("Renamed")

            // Changed elsewhere while the process was dead: the schedule, the zone and the filters.
            val elsewhere =
                daily.copy(
                    cadence = Cadence.Weekly(LocalTime.of(18, 0), DayOfWeek.FRIDAY),
                    timezone = ZoneId.of("Europe/Paris"),
                    filters = daily.filters.with(FilterField.Actors, listOf("qilin")),
                )
            repo.getResult = { Outcome.Success(elsewhere) }
            val second = handle.afterDeath()
            viewModel("s1", second).also { runCurrent() }
            // A second death must not turn the server's earlier change into the reader's.
            val restored = viewModel("s1", second.afterDeath())
            assertEquals(listOf("qilin"), state(restored).draft.selected(FilterField.Actors), "the form shows the server's change")
            restored.save()
            runCurrent()

            assertEquals(listOf("s1" to SubscriptionPatch(name = "Renamed")), repo.updateCalls)
        }

    @Test
    fun `a restored edit of one filter and the schedule keeps both over the server's`() =
        runTest {
            val handle = newHandle("s1")
            repo.getResult = { Outcome.Success(original()) }
            viewModel("s1", handle).also { runCurrent() }.apply {
                onTimeChange(LocalTime.of(7, 0))
                onToggleOption(FilterField.Actors, FilterOption("qilin", "Qilin"))
            }

            repo.getResult = {
                Outcome.Success(
                    original("Renamed elsewhere").copy(
                        cadence = Cadence.Daily(LocalTime.of(9, 0)),
                        filters = original().filters.with(FilterField.Actors, listOf("akira")),
                    ),
                )
            }
            val restored = viewModel("s1", handle.afterDeath())
            runCurrent()
            restored.save()
            runCurrent()

            val patch = repo.updateCalls.single().second
            assertNull(patch.name)
            assertEquals(mapOf(FilterField.Actors to listOf("qilin")), patch.filters)
            assertEquals(Cadence.Weekly(LocalTime.of(7, 0), DayOfWeek.MONDAY), patch.cadence)
        }
}
