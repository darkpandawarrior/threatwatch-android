package io.github.darkpandawarrior.threatwatch.feature.insights

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.isOffline
import io.github.darkpandawarrior.threatwatch.core.domain.DefaultDispatcher
import io.github.darkpandawarrior.threatwatch.core.domain.InsightRepository
import io.github.darkpandawarrior.threatwatch.core.domain.LiveCheck
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Comparison
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Coverage
import io.github.darkpandawarrior.threatwatch.core.domain.insight.EntityField
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Standout
import io.github.darkpandawarrior.threatwatch.core.domain.insight.ValueCount
import io.github.darkpandawarrior.threatwatch.core.domain.insight.WindowSample
import io.github.darkpandawarrior.threatwatch.core.domain.insight.compareWindows
import io.github.darkpandawarrior.threatwatch.core.domain.insight.coverage
import io.github.darkpandawarrior.threatwatch.core.domain.insight.topValues
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject

enum class RadarWindow(val length: Duration) {
    Day(Duration.ofHours(24)),
    Week(Duration.ofHours(168)),
    Month(Duration.ofHours(720)),
}

/** One of the two windows as it loads. Each fails and retries on its own. */
sealed interface Half {
    data object Loading : Half

    data object Failed : Half

    data class Loaded(val sample: WindowSample) : Half
}

data class RadarRow(
    val standout: Standout,
    val coverage: Coverage,
)

data class RadarState(
    val window: RadarWindow,
    val from: Instant,
    val to: Instant,
    val current: Half = Half.Loading,
    val previous: Half = Half.Loading,
    /** Null until both windows are loaded. */
    val comparison: Comparison? = null,
    /** The rows of a [Comparison.Compared], each with whether anything watches it. */
    val rows: List<RadarRow> = emptyList(),
    val field: EntityField = EntityField.Actor,
    /** The names of [field] in the current window, most stories first. */
    val values: List<ValueCount> = emptyList(),
    val allRows: Boolean = false,
    val allValues: Boolean = false,
    /** The last failed load was for want of a connection. */
    val offline: Boolean = false,
    val signedOut: Boolean = false,
    /** Every subscription with its switch as last tapped; null when the list could not be read. */
    val subscriptions: List<Subscription>? = null,
    val pauses: Map<String, PauseUiState> = emptyMap(),
)

/** The stories of the two windows, and which times they were asked for. */
private data class Load(
    val window: RadarWindow,
    val from: Instant,
    val to: Instant,
    val current: Half = Half.Loading,
    val previous: Half = Half.Loading,
    val offline: Boolean = false,
) {
    val previousFrom: Instant get() = from - window.length
}

/** [subscriptions] is null while the whole list is not known, which keeps every coverage line away. */
private data class Watchers(
    val subscriptions: List<Subscription>? = null,
    val sectionLabels: Map<String, String>? = null,
)

/** The kinds offered under "Most reported". */
val RadarFields: List<EntityField> =
    listOf(
        EntityField.Actor,
        EntityField.Malware,
        EntityField.Cve,
        EntityField.Technique,
        EntityField.Sector,
        EntityField.Country,
    )

private data class Picks(
    val field: EntityField,
    val allRows: Boolean,
    val allValues: Boolean,
)

@HiltViewModel
class RadarViewModel
    @Inject
    constructor(
        private val insights: InsightRepository,
        private val news: NewsRepository,
        private val controls: SubscriptionControls,
        private val clock: Clock,
        saved: SavedStateHandle,
        private val live: LiveCheck,
        @DefaultDispatcher private val compute: CoroutineDispatcher,
    ) : ViewModel() {
        private val window = saved.getMutableStateFlow(KEY_WINDOW, RadarWindow.Week)
        private val field = saved.getMutableStateFlow(KEY_FIELD, EntityField.Actor)
        private val allRows = saved.getMutableStateFlow(KEY_ALL_ROWS, false)
        private val allValues = saved.getMutableStateFlow(KEY_ALL_VALUES, false)

        private val signedOut = live.state.map { it.signedOut }.distinctUntilChanged()

        private val load = MutableStateFlow(newLoad())
        private val watchers = MutableStateFlow(Watchers())
        private var currentJob: Job? = null
        private var previousJob: Job? = null
        private var watchersJob: Job? = null

        private val held = MutableStateFlow(stateOf(load.value, watchers.value, emptyMap(), picks(), live.state.value.signedOut))
        val state: StateFlow<RadarState> = held.asStateFlow()

        private var quietJob: Job? = null

        /** The live check's revision that the numbers on screen were read after. */
        private var readRevision = live.state.value.revision

        init {
            viewModelScope.launch {
                // Comparing two windows of stories and matching them to subscriptions is too much for the main thread.
                combine(load, watchers, controls.pauseStates, combine(field, allRows, allValues, ::Picks), signedOut, ::stateOf)
                    .flowOn(compute)
                    .collect { held.value = it }
            }
            loadBoth()
            // Read again when the live check finds stories, but only for a radar somebody is looking at.
            viewModelScope.launch {
                combine(
                    held.subscriptionCount.map { it > 0 }.distinctUntilChanged(),
                    live.state.map { it.revision }.distinctUntilChanged(),
                    ::Pair,
                ).collect { (shown, revision) ->
                    if (shown && revision != readRevision) {
                        readRevision = revision
                        refreshQuietly()
                    }
                }
            }
        }

        fun onWindow(picked: RadarWindow) {
            if (picked == window.value) return
            window.value = picked
            allRows.value = false
            refresh()
        }

        fun onField(picked: EntityField) {
            if (picked == field.value) return
            field.value = picked
            allValues.value = false
        }

        fun onShowAllRows() {
            allRows.value = true
        }

        fun onShowAllValues() {
            allValues.value = true
        }

        /** The command bar's pause and resume: the same request the switch on the subscriptions screen makes. */
        fun setPaused(
            id: String,
            paused: Boolean,
        ) = controls.sendPaused(id, paused)

        /** The screen has told the user that a pause failed. */
        fun onPauseFailureShown(id: String) = controls.markFailureReported(id)

        /** Reads both windows again, counted back from now. */
        fun refresh() {
            quietJob?.cancel()
            readRevision = live.state.value.revision
            load.value = newLoad()
            loadBoth()
        }

        /** Reads both windows again behind the numbers on screen, and swaps them only once both have arrived. */
        private fun refreshQuietly() {
            quietJob?.cancel()
            // A window still loading for the first time is left to finish.
            if (currentJob?.isActive == true || previousJob?.isActive == true) return
            val next = newLoad()
            quietJob =
                viewModelScope.launch {
                    val current = async { half(insights.storiesIn(next.from, next.to)) }
                    val previous = async { half(insights.storiesIn(next.previousFrom, next.from)) }
                    val read = next.copy(current = current.await(), previous = previous.await())
                    if (read.current is Half.Loaded && read.previous is Half.Loaded) load.value = read
                }
        }

        fun retryCurrent() {
            load.update { it.copy(current = Half.Loading) }
            loadCurrent()
        }

        fun retryPrevious() {
            load.update { it.copy(previous = Half.Loading) }
            loadPrevious()
        }

        /**
         * Reads the subscriptions again. The screen calls it each time it comes to the front, because one may
         * have been paused, added or deleted since.
         */
        fun refreshSubscriptions() {
            watchersJob?.cancel()
            watchersJob =
                viewModelScope.launch {
                    val all = insights.allSubscriptions().getOrNull()
                    watchers.value = Watchers(all, all?.let { sectionLabels(it) })
                }
        }

        /** Null when no subscription needs them, or when they could not be read. */
        private suspend fun sectionLabels(subscriptions: List<Subscription>): Map<String, String>? {
            if (subscriptions.none { it.filters[FilterField.Categories].isNotEmpty() }) return null
            return news.sections().getOrNull()?.associate { it.key to it.label }
        }

        private fun newLoad(): Load {
            val to = clock.instant().truncatedTo(ChronoUnit.SECONDS)
            return Load(window.value, to - window.value.length, to)
        }

        private fun loadBoth() {
            loadCurrent()
            loadPrevious()
        }

        private fun loadCurrent() {
            currentJob?.cancel()
            val asked = load.value
            currentJob =
                viewModelScope.launch {
                    val result = insights.storiesIn(asked.from, asked.to)
                    load.update { it.copy(current = half(result), offline = result.errorOrNull()?.isOffline() == true) }
                }
        }

        private fun loadPrevious() {
            previousJob?.cancel()
            val asked = load.value
            previousJob =
                viewModelScope.launch {
                    val half = half(insights.storiesIn(asked.previousFrom, asked.from))
                    load.update { it.copy(previous = half) }
                }
        }

        private fun half(result: Outcome<WindowSample>): Half =
            when (result) {
                is Outcome.Success -> Half.Loaded(result.value)
                is Outcome.Failure -> Half.Failed
            }

        private fun picks() = Picks(field.value, allRows.value, allValues.value)

        private fun stateOf(
            load: Load,
            watchers: Watchers,
            pauses: Map<String, PauseUiState>,
            picks: Picks,
            signedOut: Boolean,
        ): RadarState {
            val current = (load.current as? Half.Loaded)?.sample
            val previous = (load.previous as? Half.Loaded)?.sample
            val comparison = if (current != null && previous != null) compareWindows(current, previous) else null
            // The switch shows the user's last tap at once; a claim about what is watched waits for the server.
            val subscriptions =
                watchers.subscriptions?.map { held ->
                    pauses[held.id]?.let { held.copy(isPaused = it.confirmed) } ?: held
                }
            return RadarState(
                window = load.window,
                from = load.from,
                to = load.to,
                current = load.current,
                previous = load.previous,
                comparison = comparison,
                rows =
                    (comparison as? Comparison.Compared)?.rows.orEmpty().map {
                        RadarRow(it, it.coverage(subscriptions, watchers.sectionLabels))
                    },
                field = picks.field,
                values = current?.let { topValues(it.stories, picks.field) }.orEmpty(),
                allRows = picks.allRows,
                allValues = picks.allValues,
                offline = load.offline,
                signedOut = signedOut,
                subscriptions =
                    watchers.subscriptions?.map { held ->
                        pauses[held.id]?.let { held.copy(isPaused = it.desired) } ?: held
                    },
                pauses = pauses,
            )
        }

        private companion object {
            const val KEY_WINDOW = "window"
            const val KEY_FIELD = "field"
            const val KEY_ALL_ROWS = "all_rows"
            const val KEY_ALL_VALUES = "all_values"
        }
    }
