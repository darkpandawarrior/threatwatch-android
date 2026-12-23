package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.darkpandawarrior.threatwatch.core.domain.InsightRepository
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.ExportFormat
import io.github.darkpandawarrior.threatwatch.core.model.ExportSink
import io.github.darkpandawarrior.threatwatch.core.model.ExportState
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.security.export.ExportSession
import io.github.darkpandawarrior.threatwatch.core.security.export.readForExport
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** Where a delete asked for on this screen stands. */
sealed interface Deletion {
    data object Idle : Deletion

    data object Running : Deletion

    data class Failed(
        val error: DataError,
    ) : Deletion

    data object Done : Deletion
}

/**
 * One subscription and the stories it matches, as TWO INDEPENDENT loads that both start in `init`: the
 * subscription (`get`, cache-first) and the match list (a pager). Neither waits for the other.
 *
 * The screen forwards the pager's refresh state through [onMatchesState]; [state] is [reduceDetail] of the two.
 * [retry] reloads only the half that failed.
 */
@HiltViewModel
class SubscriptionDetailViewModel
    @Inject
    constructor(
        private val repository: SubscriptionRepository,
        private val controls: SubscriptionControls,
        private val labels: CategoryLabels,
        ticker: MinuteTicker,
        savedState: SavedStateHandle,
        private val news: NewsRepository,
        private val insights: InsightRepository,
    ) : ViewModel() {
        val id: String = checkNotNull(savedState.get<String>(SubscriptionDetailRoute.Args.ID)) { "SubscriptionDetailRoute.id missing" }

        private val subscription = MutableStateFlow<Outcome<Subscription>?>(null)
        private val matchesLoad = MutableStateFlow<MatchesLoad>(MatchesLoad.Loading)
        private val matchesGeneration = MutableStateFlow(0)

        val state: StateFlow<DetailState> =
            combine(subscription, matchesLoad, ::reduceDetail).stateIn(viewModelScope, SharingStarted.Eagerly, DetailState.Loading)

        /** The reader's zone and today in it. The chart is counted again when either has changed. */
        private val chartDay = MutableStateFlow(dayOf(Instant.now()))

        private val _matchCount = MutableStateFlow<Int?>(null)

        /** How many stories the server says match, null until the first page of this preview lands. */
        val matchCount: StateFlow<Int?> = _matchCount

        @OptIn(ExperimentalCoroutinesApi::class)
        val matches: Flow<PagingData<StoryCard>> =
            matchesGeneration
                .flatMapLatest {
                    _matchCount.value = null
                    repository.matches(id) { _matchCount.value = it }
                }.cachedIn(viewModelScope)

        /** Up to [ACTIVITY_PAGES] requests per set of filters and day, for the newest matches of the chart's days. [retryMatches] asks again. */
        @OptIn(ExperimentalCoroutinesApi::class)
        val activity: StateFlow<MatchActivity> =
            combine(
                subscription.map { (it as? Outcome.Success)?.value?.filters }.filterNotNull().distinctUntilChanged(),
                matchesGeneration,
                chartDay,
            ) { filters, _, day -> filters to day }
                .flatMapLatest { (filters, day) ->
                    flow {
                        emit(MatchActivity.Loading)
                        val (zone, today) = day
                        val from = today.minusDays(ACTIVITY_DAYS - 1L).atStartOfDay(zone).toInstant()
                        emit(
                            when (val sample = insights.cardsIn(filters, from, Instant.now(), ACTIVITY_PAGES)) {
                                is Outcome.Success -> matchActivity(sample.value, today, zone)
                                is Outcome.Failure -> MatchActivity.Failed
                            },
                        )
                    }
                }.stateIn(viewModelScope, SharingStarted.Lazily, MatchActivity.Loading)

        private val export = ExportSession()

        /** Null while nothing is being exported. */
        val exportState: StateFlow<ExportState?> = export.state

        /** [listed] are the matches on the screen, which may be fewer than the server has. */
        fun openExport(listed: List<StoryCard>) =
            export.open(viewModelScope, listed.map { it.activityKey }, _matchCount.value ?: listed.size) {
                readForExport(repository, news, id, it)
            }

        fun saveExport(
            format: ExportFormat,
            sink: ExportSink,
        ) = export.save(viewModelScope, format, sink)

        fun dismissExport() = export.dismiss()

        /** This screen showed the failure first, so it keeps showing it. */
        private var holdsFailure = false

        val pauseState: StateFlow<PauseUiState?> =
            controls.pauseStates.map { all -> all[id]?.let(::asShownHere) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

        /** A failure the list has already told the user about is not told again here. */
        private fun asShownHere(state: PauseUiState): PauseUiState {
            if (state.lastError == null) holdsFailure = false
            return if (state.reported && !holdsFailure) state.copy(lastError = null) else state
        }

        /** The banner is in front of the user. */
        fun onFailureShown() {
            holdsFailure = true
            controls.markFailureReported(id)
        }

        val now: StateFlow<Instant> =
            ticker.ticks().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), Instant.now())

        private val _categoryLabels = MutableStateFlow<Map<String, String>>(emptyMap())

        /** Category ids to their section labels. Until it lands, or if it fails, the chips show the raw id. */
        val categoryLabels: StateFlow<Map<String, String>> = _categoryLabels

        init {
            viewModelScope.launch { _categoryLabels.value = labels.get() }
            loadSubscription()
            // The editor saves while this screen waits underneath it, and a resume moves the next fire time. Every
            // write reaches the repository's copy, so what is shown follows it; new filters also reload the preview.
            viewModelScope.launch {
                repository.observe(id).filterNotNull().collect { latest ->
                    val shown = (subscription.value as? Outcome.Success)?.value ?: return@collect
                    subscription.value = Outcome.Success(latest)
                    if (latest.filters != shown.filters) retryMatches()
                }
            }
            // A pager is lazy: collecting it here starts the matches load now, in parallel with `get`, and the
            // cache lets the screen replay it. The screen's own collector takes over the paging hints.
            viewModelScope.launch { matches.collect { } }
        }

        /** The screen is shown, or a minute has passed on it: a next run that has gone by is read again. */
        fun onShown(at: Instant) {
            chartDay.value = dayOf(at)
            viewModelScope.launch { repository.refreshDue(at) }
        }

        fun onMatchesState(load: MatchesLoad) {
            matchesLoad.value = load
        }

        private val _deletion = MutableStateFlow<Deletion>(Deletion.Idle)
        val deletion: StateFlow<Deletion> = _deletion

        /** The dialog has already asked. A second tap while one is running does nothing. */
        fun delete() {
            if (_deletion.value == Deletion.Running || _deletion.value == Deletion.Done) return
            _deletion.value = Deletion.Running
            viewModelScope.launch {
                _deletion.value =
                    when (val result = controls.delete(id)) {
                        is Outcome.Failure -> Deletion.Failed(result.error)
                        is Outcome.Success -> Deletion.Done
                    }
            }
        }

        fun onDeleteDismissed() {
            if (_deletion.value is Deletion.Failed) _deletion.value = Deletion.Idle
        }

        fun onTogglePause(paused: Boolean) = controls.setPaused(id, paused)

        /** Reloads whichever halves failed, and only those. */
        fun retry() {
            if (subscription.value is Outcome.Failure) loadSubscription()
            if (matchesLoad.value is MatchesLoad.Failed) retryMatches()
        }

        fun retryMatches() {
            matchesLoad.value = MatchesLoad.Loading
            matchesGeneration.update { it + 1 }
        }

        private fun dayOf(at: Instant): Pair<ZoneId, LocalDate> {
            val zone = ZoneId.systemDefault()
            return zone to at.atZone(zone).toLocalDate()
        }

        private fun loadSubscription() {
            subscription.value = null
            viewModelScope.launch { subscription.value = repository.get(id) }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
