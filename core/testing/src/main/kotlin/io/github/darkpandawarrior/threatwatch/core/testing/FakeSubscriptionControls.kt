package io.github.darkpandawarrior.threatwatch.core.testing

import io.github.darkpandawarrior.threatwatch.core.domain.PauseEvent
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * A [SubscriptionControls] that records what the screen asked for. [emit] plays a failed pause from the
 * server; [deleteResult] scripts the commit. [deleteGate] (when set) holds `delete` open.
 */
class FakeSubscriptionControls : SubscriptionControls {
    private val states = MutableStateFlow<Map<String, PauseUiState>>(emptyMap())
    override val pauseStates: StateFlow<Map<String, PauseUiState>> = states

    private val events = Channel<PauseEvent>(Channel.BUFFERED)
    override val pauseEvents: Flow<PauseEvent> = events.receiveAsFlow()

    val pauseCalls = mutableListOf<Pair<String, Boolean>>()
    val deleteCalls = mutableListOf<String>()
    val detachedDeletes = mutableListOf<String>()
    var deleteResult: (String) -> Outcome<Unit> = { Outcome.Success(Unit) }

    fun setState(
        id: String,
        state: PauseUiState,
    ) {
        states.value = states.value + (id to state)
    }

    fun emit(event: PauseEvent) {
        events.trySend(event)
    }

    override fun setPaused(
        id: String,
        paused: Boolean,
    ) {
        pauseCalls += id to paused
        states.value = states.value + (id to PauseUiState(desired = paused, confirmed = !paused, syncing = true))
    }

    override fun sendPaused(
        id: String,
        paused: Boolean,
    ) = setPaused(id, paused)

    override suspend fun delete(id: String): Outcome<Unit> {
        deleteCalls += id
        return deleteResult(id)
    }

    override fun deleteDetached(id: String) {
        detachedDeletes += id
    }
}
