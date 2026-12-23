package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject
import kotlin.random.Random
import kotlin.time.TimeSource

/** Runs one attack at a time, or all of them one after another. Leaving the screen does not stop a run. */
@HiltViewModel
class LabViewModel
    @Inject
    constructor(
        private val lab: AttackLab,
    ) : ViewModel() {
        private val _state = MutableStateFlow(LabState(lab.attacks.map { CardState(it.info) }))
        val state: StateFlow<LabState> = _state.asStateFlow()

        private var job: Job? = null

        fun run(id: String) = start(listOf(id))

        /** Every attack in order, with one seed. */
        fun runAll() = start(lab.attacks.map { it.info.id })

        /** Cancels the run. The attack puts back what it changed as it goes. */
        fun stop() {
            job?.cancel()
        }

        private fun start(ids: List<String>) {
            if (job?.isActive == true) return
            val seed = Random.nextLong(1, 1_000_000)
            job =
                viewModelScope.launch {
                    ids.forEach { id ->
                        val attack = lab.attacks.firstOrNull { it.info.id == id } ?: return@forEach
                        val started = TimeSource.Monotonic.markNow()
                        card(id) { CardState(attack.info, running = true, seed = seed, startedAt = Instant.now()) }
                        try {
                            lab.run(attack, seed).collect { event -> card(id) { it.on(event) } }
                        } finally {
                            // A cancelled run leaves no verdict, and its unjudged shots count for nothing.
                            card(id) { it.copy(running = false, waiting = 0, tookMs = started.elapsedNow().inWholeMilliseconds) }
                        }
                    }
                }
        }

        private fun card(
            id: String,
            change: (CardState) -> CardState,
        ) = _state.update { state -> state.copy(cards = state.cards.map { if (it.info.id == id) change(it) else it }) }
    }
