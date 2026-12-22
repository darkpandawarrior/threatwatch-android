package io.github.darkpandawarrior.threatwatch.core.data.subscription

import io.github.darkpandawarrior.threatwatch.core.domain.PauseEvent
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.network.auth.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [SubscriptionControls]: pause delegates to [PauseCoordinator]. Delete is the repository call made
 * non-cancellable, so a screen that leaves inside its undo window still commits the delete.
 */
@Singleton
class SubscriptionControlsImpl
    @Inject
    constructor(
        private val pause: PauseCoordinator,
        private val repository: SubscriptionRepository,
        @ApplicationScope private val scope: CoroutineScope,
    ) : SubscriptionControls {
        override val pauseStates: StateFlow<Map<String, PauseUiState>> get() = pause.states
        override val pauseEvents: Flow<PauseEvent> get() = pause.events

        override fun markFailureReported(id: String) = pause.markFailureReported(id)

        override fun setPaused(
            id: String,
            paused: Boolean,
        ) = pause.setPaused(id, paused)

        override fun sendPaused(
            id: String,
            paused: Boolean,
        ) = pause.setPaused(id, paused, resend = true)

        override suspend fun delete(id: String): Outcome<Unit> = withContext(NonCancellable) { repository.delete(id) }

        override fun deleteDetached(id: String) {
            scope.launch { repository.delete(id) }
        }
    }
