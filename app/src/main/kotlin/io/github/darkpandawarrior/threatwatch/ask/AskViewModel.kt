package io.github.darkpandawarrior.threatwatch.ask

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.InsightRepository
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.domain.ask.AskEngine
import io.github.darkpandawarrior.threatwatch.core.domain.insight.EntityField
import io.github.darkpandawarrior.threatwatch.core.domain.insight.topValues
import io.github.darkpandawarrior.threatwatch.feature.feed.AskedFeed
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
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

/** What the Ask sheet knows on every screen, and what it sends to the engine. */
@HiltViewModel
internal class AskViewModel
    @Inject
    constructor(
        private val engine: AskEngine,
        private val insights: InsightRepository,
        private val controls: SubscriptionControls,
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

        /** Words for the engine to read as filters. */
        fun understand(words: String) {
            viewModelScope.launch {
                val understood = engine.understand(words)
                _pending.value = AskedFeed(understood.query, understood.source, understood.dropped)
            }
        }

        /** Words to search for as they are. */
        fun search(words: String) {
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
        }
    }
