package io.github.darkpandawarrior.threatwatch.feature.feed

import io.github.darkpandawarrior.threatwatch.core.domain.ask.AskSource
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.darkpandawarrior.threatwatch.core.domain.FeedCacheStatus
import io.github.darkpandawarrior.threatwatch.core.domain.FeedFreshness
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.InsightRepository
import io.github.darkpandawarrior.threatwatch.core.domain.LiveCheck
import io.github.darkpandawarrior.threatwatch.core.domain.LiveState
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FeedFiltersCodec
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.FilterOption
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Section
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

sealed interface SectionsState {
    data object Loading : SectionsState

    data class Loaded(val sections: List<Section>) : SectionsState

    data class Failed(val error: DataError) : SectionsState
}

/** The values offered by the open type-ahead picker. */
sealed interface PickerState {
    data object Loading : PickerState

    data class Ready(
        val field: FilterField,
        val options: List<FilterOption>,
    ) : PickerState

    data class Failed(val error: DataError) : PickerState
}

/** What the user does in the type-ahead picker of one filter field. */
sealed interface PickerEvent {
    data class Open(val field: FilterField) : PickerEvent

    data class Query(val text: String) : PickerEvent

    data object Retry : PickerEvent

    data object Close : PickerEvent
}

/**
 * Holds what the user typed, which section is selected, the filters, and the paged stories for those three.
 *
 * Search is `query -> debounce -> distinctUntilChanged -> flatMapLatest { repository.feed }`:
 * keystrokes inside [SEARCH_DEBOUNCE_MS] collapse to one request, and `flatMapLatest` cancels the previous
 * request's collection, so a slow answer to an old query can never replace the answer to a newer one
 * (the staleness bug a plain `launch` per keystroke has). A section change is not debounced: it is a tap,
 * not typing, and starts a fresh pager at once. Filters join the same pipeline and also apply at once.
 *
 * The stories are grouped by day. Collapsing a day only filters the pages already held, so it asks the
 * server for nothing new unless the list then runs short. The query, section, filters, collapsed days and
 * open picker all survive process death through [SavedStateHandle].
 *
 * Behind [FilteredFeedRoute] the same class holds one filtered list. The route's filters are only where the saved
 * filters start, so an edit made on the screen wins after process death, and the list counts itself, so the main
 * feed's total is left alone.
 */
@HiltViewModel
class FeedViewModel
    @Inject
    constructor(
        private val repository: NewsRepository,
        cacheStatus: FeedCacheStatus,
        savedState: SavedStateHandle,
        private val check: LiveCheck,
        private val insights: InsightRepository,
        private val clock: Clock = Clock.systemUTC(),
    ) : ViewModel() {
        /** The last check, for the status line. */
        val live: StateFlow<LiveState> = check.state

        private val _query = savedState.getMutableStateFlow(KEY_QUERY, "")
        val query: StateFlow<String> = _query.asStateFlow()

        private val _section = savedState.getMutableStateFlow<String?>(KEY_SECTION, null)
        val selectedSection: StateFlow<String?> = _section.asStateFlow()

        private val routeFilters: String? = savedState[FilteredFeedRoute.Args.ENCODED_FILTERS]
        private val startFilters: FeedFilters? = routeFilters?.let(FeedFiltersCodec::decode)

        /** True when the filtered list's route cannot be read. Nothing is asked of the server then. */
        val unreadableRoute: Boolean = routeFilters != null && startFilters == null

        private val _filters = savedState.getMutableStateFlow(KEY_FILTERS, startFilters ?: FeedFilters())
        val filters: StateFlow<FeedFilters> = _filters.asStateFlow()

        private val _readBy = savedState.getMutableStateFlow<AskSource?>(KEY_READ_BY, null)
        private val _dropped = savedState.getMutableStateFlow(KEY_DROPPED, ArrayList<String>())

        /** Who read the words behind the query on screen, or null when nobody had to. */
        val askNote: Flow<AskNote?> = combine(_readBy, _dropped) { by, dropped -> by?.let { AskNote(it, dropped) } }

        /** The query [onAsked] is on its way to. Its parts arrive one by one, and a mix of old and new asks for nothing. */
        private var awaited: FeedQuery? = null

        /** Shows what the Ask bar asked for, in place of the search, section and filters that were on. */
        fun onAsked(asked: AskedFeed) {
            awaited = asked.query.copy(text = asked.query.text.trim())
            _query.value = asked.query.text
            _section.value = asked.query.sectionKey
            _filters.value = asked.query.filters
            _readBy.value = asked.source
            _dropped.value = ArrayList(asked.dropped)
        }

        fun onAskNoteDismissed() {
            _readBy.value = null
        }

        private val _collapsedDays = savedState.getMutableStateFlow(KEY_COLLAPSED, emptySet<LocalDate>())
        val collapsedDays: StateFlow<Set<LocalDate>> = _collapsedDays.asStateFlow()

        private val _pickerField = savedState.getMutableStateFlow<FilterField?>(KEY_PICKER_FIELD, null)
        val pickerField: StateFlow<FilterField?> = _pickerField.asStateFlow()

        private val _pickerQuery = savedState.getMutableStateFlow(KEY_PICKER_QUERY, "")
        val pickerQuery: StateFlow<String> = _pickerQuery.asStateFlow()

        private val pickerRetry = MutableStateFlow(0)

        /** Debounced like the search box, and an older slow answer never replaces a newer one. */
        @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
        val pickerOptions: StateFlow<PickerState> =
            combine(_pickerField, _pickerQuery.map { it.trim() }, ::Pair)
                .debounce { (_, text) -> if (text.isEmpty()) 0L else SEARCH_DEBOUNCE_MS }
                .distinctUntilChanged()
                .combine(pickerRetry) { request, _ -> request }
                .flatMapLatest { (field, text) ->
                    flow {
                        if (field == null) return@flow
                        emit(PickerState.Loading)
                        emit(
                            when (val result = repository.filterOptions(field, text)) {
                                is Outcome.Success -> PickerState.Ready(field, result.value)
                                is Outcome.Failure -> PickerState.Failed(result.error)
                            },
                        )
                    }
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PickerState.Loading)

        private val _sections = MutableStateFlow<SectionsState>(SectionsState.Loading)
        val sections: StateFlow<SectionsState> = _sections.asStateFlow()

        private val ownTotal = MutableStateFlow<Int?>(null)

        /** How many stories the current query matches in total (null until the first page lands). */
        val total: StateFlow<Int?> = if (routeFilters == null) repository.feedTotal else ownTotal.asStateFlow()

        /**
         * When the saved copy on screen was fetched, or null while the feed is live. Only the plain feed is
         * cached, so a section, a search or a filter hides the notice at once: it would be describing the wrong list.
         */
        val offlineSince: StateFlow<Instant?> =
            combine(cacheStatus.freshness, _query, _section, _filters) { freshness, text, section, filters ->
                (freshness as? FeedFreshness.Offline)?.cachedAt?.takeIf { text.isBlank() && section == null && filters.isEmpty }
            }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

        private val _asked = MutableStateFlow<FeedQuery?>(null)

        /**
         * The query the list was last asked for. A request that fails delivers no rows, so the rows of the query
         * before stay in the list; the screen compares this with the query they carry and does not show them.
         */
        val asked: StateFlow<FeedQuery?> = _asked.asStateFlow()

        private val _loadedAt = MutableStateFlow<Instant?>(null)

        /** When the list now on screen was asked of the server or the saved copy. */
        val loadedAt: StateFlow<Instant?> = _loadedAt.asStateFlow()

        @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
        private val grouped: Flow<PagingData<FeedRow>> =
            combine(
                // Clearing the box is immediate; only non-empty typing waits for the pause.
                _query.map { it.trim() }.debounce { if (it.isEmpty() || it == awaited?.text) 0L else SEARCH_DEBOUNCE_MS }.distinctUntilChanged(),
                _section,
                _filters,
            ) { text, section, filters -> FeedQuery(sectionKey = section, text = text, filters = filters) }
                .filter { awaited == null || it == awaited }
                .distinctUntilChanged()
                // A filtered list with nothing left to filter by is on its way back; it must not fetch the whole feed.
                .filterNot { routeFilters != null && it.filters.isEmpty }
                .onEach {
                    awaited = null
                    ownTotal.value = null
                    _loadedAt.value = null
                    _asked.value = it
                }.flatMapLatest { query ->
                    pages(query).map {
                        _loadedAt.value = clock.instant()
                        it.groupedByDay(ZoneId.systemDefault(), query)
                    }
                }
                .cachedIn(viewModelScope)

        val feed: Flow<PagingData<FeedRow>> =
            combine(grouped, _collapsedDays) { pages, collapsed -> pages.without(collapsed) }.cachedIn(viewModelScope)

        init {
            loadSections()
        }

        /**
         * New stories waiting for the plain feed. A narrowed list says nothing: whether they belong in it is not known.
         * A section or search list picks them up on its next reload, not by itself.
         */
        val newCount: StateFlow<Int> =
            combine(check.state, _query, _section, _filters) { state, text, section, filters ->
                if (routeFilters == null && text.isBlank() && section == null && filters.isEmpty) state.newKeys.size else 0
            }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), 0)

        /** The soonest alert a subscription that is on will send, or null when none is known. Read again once due. */
        @OptIn(ExperimentalCoroutinesApi::class)
        val nextAlertAt: StateFlow<Instant?> =
            check.state
                .map { it.revision }
                .distinctUntilChanged()
                .transformLatest { if (routeFilters == null) followAlerts(::emit) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

        /**
         * Passes on the soonest alert, waits for its time and reads the subscriptions again for the one after. A
         * time that has passed and is still the answer means the server has not moved it on: it is asked again
         * shortly. With no time at all there is nothing to wait for.
         * A read that fails ends the wait; the next check that finds something starts it again.
         */
        private suspend fun followAlerts(show: suspend (Instant?) -> Unit) {
            while (true) {
                val all = (insights.allSubscriptions() as? Outcome.Success)?.value.orEmpty()
                val times = all.filterNot { it.isPaused }.mapNotNull { it.nextFireAt }
                val now = clock.instant()
                val next = times.filter { it.isAfter(now) }.minOrNull()
                show(next)
                if (times.isEmpty()) return
                // A millisecond over, so that the time has passed when it is read again.
                delay(next?.let { Duration.between(now, it).toMillis() + 1 } ?: ALERT_REREAD_MS)
            }
        }

        fun onShowNew() {
            viewModelScope.launch { check.showNew() }
        }

        private fun pages(query: FeedQuery) =
            if (routeFilters == null) repository.feed(query) else repository.feed(query, onTotal = { ownTotal.value = it })

        fun onQueryChange(text: String) {
            awaited = null
            _query.value = text
        }

        fun onSectionSelected(key: String?) {
            awaited = null
            _section.value = key
        }

        fun onFiltersChange(filters: FeedFilters) {
            awaited = null
            _filters.value = filters
        }

        fun onToggleDay(day: LocalDate) {
            _collapsedDays.update { if (day in it) it - day else it + day }
        }

        fun onPicker(event: PickerEvent) {
            when (event) {
                is PickerEvent.Open -> {
                    // The text first, so the new field is never looked up with the old field's text.
                    _pickerQuery.value = ""
                    _pickerField.value = event.field
                }
                is PickerEvent.Query -> _pickerQuery.value = event.text
                PickerEvent.Retry -> pickerRetry.update { it + 1 }
                PickerEvent.Close -> _pickerField.value = null
            }
        }

        /** Loads the section list; also the retry after a failure. A loaded list is not fetched again. */
        fun loadSections() {
            if (_sections.value is SectionsState.Loaded) return
            _sections.value = SectionsState.Loading
            viewModelScope.launch {
                _sections.value =
                    when (val result = repository.sections()) {
                        is Outcome.Success -> SectionsState.Loaded(result.value)
                        is Outcome.Failure -> SectionsState.Failed(result.error)
                    }
            }
        }

        companion object {
            const val SEARCH_DEBOUNCE_MS = 300L
            private const val STOP_TIMEOUT_MS = 5_000L
            private const val ALERT_REREAD_MS = 60_000L
            private const val KEY_READ_BY = "ask_read_by"
            private const val KEY_DROPPED = "ask_dropped"
            private const val KEY_QUERY = "query"
            private const val KEY_SECTION = "section"
            private const val KEY_FILTERS = "filters"
            private const val KEY_COLLAPSED = "collapsedDays"
            private const val KEY_PICKER_FIELD = "pickerField"
            private const val KEY_PICKER_QUERY = "pickerQuery"
        }
    }
