package io.github.darkpandawarrior.threatwatch.ask

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.InsightRepository
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.domain.ask.AskEngine
import io.github.darkpandawarrior.threatwatch.core.domain.insight.EntityField
import io.github.darkpandawarrior.threatwatch.core.domain.insight.topValues
import io.github.darkpandawarrior.threatwatch.feature.feed.AskedFeed
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A watch the Ask sheet can open, pause or resume. */
internal data class AskWatch(
    val id: String,
    val name: String,
    val paused: Boolean,
)

/** A name a story of the last week carries, and in how many of them. */
internal data class AskName(
    val field: EntityField,
    val name: String,
    val stories: Int,
)

/** The newest [stories] that hold [words], out of [count]. Null when the server could not be asked. */
internal data class AskMatches(
    val words: String,
    val stories: List<StoryCard>,
    val count: Int?,
)

/** What the Ask sheet knows on every screen, and what it sends to the engine. */
@HiltViewModel
internal class AskViewModel
    @Inject
    constructor(
        private val engine: AskEngine,
        private val insights: InsightRepository,
        private val controls: SubscriptionControls,
        private val news: NewsRepository,
    ) : ViewModel() {
        private val held = MutableStateFlow<List<AskWatch>>(emptyList())

        val watches: StateFlow<List<AskWatch>> =
            combine(held, controls.pauseStates) { list, pauses ->
                list.map { watch -> pauses[watch.id]?.let { watch.copy(paused = it.desired) } ?: watch }
            }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

        private val _names = MutableStateFlow<List<AskName>>(emptyList())
        val names: StateFlow<List<AskName>> = _names.asStateFlow()

        private val _pending = MutableStateFlow<AskedFeed?>(null)

        /** A question for the Now screen that it has not taken yet. */
        val pending: StateFlow<AskedFeed?> = _pending.asStateFlow()

        private val typed = MutableStateFlow("")

        /**
         * The stories that hold the typed words, as they are typed. Keystrokes inside [SEARCH_DEBOUNCE_MS] make one
         * request, and `flatMapLatest` cancels the request for older words, so its answer can never replace a newer one.
         */
        @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
        val matches: StateFlow<AskMatches?> =
            typed
                .debounce { if (it.length < SEARCH_FROM) 0L else SEARCH_DEBOUNCE_MS }
                .distinctUntilChanged()
                .flatMapLatest { words ->
                    flow {
                        emit(null)
                        if (words.length < SEARCH_FROM) return@flow
                        val answer = (news.search(words, SEARCH_ROWS) as? Outcome.Success)?.value
                        emit(AskMatches(words, answer?.cards.orEmpty(), answer?.serverCount))
                    }
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

        /** Every change of the words in the sheet. */
        fun onWords(words: String) {
            typed.value = words.trim()
        }

        private val asked = MutableStateFlow<Map<String, String>>(emptyMap())

        /** The watch a pause or resume from here failed for, as an id and a name, until it has been said. */
        val pauseFailed: StateFlow<Pair<String, String>?> =
            combine(asked, controls.pauseStates) { waiting, pauses ->
                waiting.entries
                    .firstOrNull { (id, _) -> pauses[id]?.let { it.lastError != null && !it.reported } == true }
                    ?.let { it.key to it.value }
            }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

        init {
            // A pause that went through is forgotten, so a later failure from another screen is not said here.
            viewModelScope.launch {
                controls.pauseStates.collect { pauses ->
                    asked.update { waiting ->
                        waiting.filterKeys { id -> pauses[id]?.let { it.syncing || (it.lastError != null && !it.reported) } ?: true }
                    }
                }
            }
        }

        private var loading: Job? = null

        /** Reads the watches and the names again, so a sheet opened after a sign-out lists neither. */
        fun open(now: Instant = Instant.now()) {
            viewModelScope.launch { engine.refreshModel() }
            loading?.cancel()
            held.value = emptyList()
            _names.value = emptyList()
            typed.value = ""
            loading =
                viewModelScope.launch {
                    (insights.allSubscriptions() as? Outcome.Success)?.let { found ->
                        held.value = found.value.map { AskWatch(it.id, it.name, it.isPaused) }
                    }
                    (insights.storiesIn(now - NAMES_FROM, now) as? Outcome.Success)?.let { found ->
                        _names.value =
                            listOf(EntityField.Actor, EntityField.Malware, EntityField.Cve).flatMap { field ->
                                topValues(found.value.stories, field).map { AskName(field, it.name, it.stories) }
                            }
                    }
                }
        }

        private var understanding: Job? = null

        /** Words for the engine to read as filters. A newer question ends this one, so its answer can't come in late. */
        fun understand(words: String) {
            understanding?.cancel()
            understanding =
                viewModelScope.launch {
                    val understood = engine.understand(words)
                    _pending.value = AskedFeed(understood.query, understood.source, understood.dropped)
                }
        }

        /** Words to search for as they are. */
        fun search(words: String) {
            understanding?.cancel()
            _pending.value = AskedFeed(FeedQuery(text = words.trim()))
        }

        fun onPendingTaken() {
            _pending.value = null
        }

        fun setPaused(
            id: String,
            name: String,
            paused: Boolean,
        ) {
            asked.update { it + (id to name) }
            controls.sendPaused(id, paused)
        }

        fun onPauseFailureShown(id: String) {
            asked.update { it - id }
            controls.markFailureReported(id)
        }

        private companion object {
            val NAMES_FROM: Duration = Duration.ofDays(7)
            const val SEARCH_DEBOUNCE_MS = 300L

            /** One letter is in nearly every story. */
            const val SEARCH_FROM = 2
            const val SEARCH_ROWS = 5
        }
    }
