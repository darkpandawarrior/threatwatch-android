package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.darkpandawarrior.threatwatch.core.domain.FeedCacheStatus
import io.github.darkpandawarrior.threatwatch.core.domain.FeedFreshness
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Section
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

sealed interface SectionsState {
    data object Loading : SectionsState

    data class Loaded(val sections: List<Section>) : SectionsState

    data class Failed(val error: DataError) : SectionsState
}

/**
 * The feed's brain: what the user typed, which section is selected, and the paged stories for that pair.
 *
 * Search is `query -> debounce -> distinctUntilChanged -> flatMapLatest { repository.feed }`:
 * keystrokes inside [SEARCH_DEBOUNCE_MS] collapse to one request, and `flatMapLatest` cancels the previous
 * request's collection, so a slow answer to an old query can never replace the answer to a newer one
 * (the staleness bug a plain `launch` per keystroke has). A section change is not debounced: it is a tap,
 * not typing, and starts a fresh pager at once. Both survive process death through [SavedStateHandle].
 */
@HiltViewModel
class FeedViewModel
    @Inject
    constructor(
        private val repository: NewsRepository,
        cacheStatus: FeedCacheStatus,
        savedState: SavedStateHandle,
    ) : ViewModel() {
        private val _query = savedState.getMutableStateFlow(KEY_QUERY, "")
        val query: StateFlow<String> = _query.asStateFlow()

        private val _section = savedState.getMutableStateFlow<String?>(KEY_SECTION, null)
        val selectedSection: StateFlow<String?> = _section.asStateFlow()

        private val _sections = MutableStateFlow<SectionsState>(SectionsState.Loading)
        val sections: StateFlow<SectionsState> = _sections.asStateFlow()

        /** How many stories the current query matches in total (null until the first page lands). */
        val total: StateFlow<Int?> = repository.feedTotal

        /**
         * When the saved copy on screen was fetched, or null while the feed is live. Only the plain feed is
         * cached, so a section or a search hides the notice at once: it would be describing the wrong list.
         */
        val offlineSince: StateFlow<Instant?> =
            combine(cacheStatus.freshness, _query, _section) { freshness, text, section ->
                (freshness as? FeedFreshness.Offline)?.cachedAt?.takeIf { text.isBlank() && section == null }
            }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

        @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
        val feed: Flow<PagingData<StoryCard>> =
            combine(
                // Clearing the box is immediate; only non-empty typing waits for the pause.
                _query.map { it.trim() }.debounce { if (it.isEmpty()) 0L else SEARCH_DEBOUNCE_MS }.distinctUntilChanged(),
                _section,
            ) { text, section -> FeedQuery(sectionKey = section, text = text) }
                .distinctUntilChanged()
                .flatMapLatest { repository.feed(it) }
                .cachedIn(viewModelScope)

        init {
            loadSections()
        }

        fun onQueryChange(text: String) {
            _query.value = text
        }

        fun onSectionSelected(key: String?) {
            _section.value = key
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
            private const val KEY_QUERY = "query"
            private const val KEY_SECTION = "section"
        }
    }
