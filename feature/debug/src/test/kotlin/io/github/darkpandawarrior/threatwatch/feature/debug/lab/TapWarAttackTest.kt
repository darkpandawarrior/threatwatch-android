package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import io.github.darkpandawarrior.threatwatch.core.data.subscription.PauseCoordinator
import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionCache
import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionControlsImpl
import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionErrorSink
import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionRepositoryImpl
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.network.BackendConfig
import io.github.darkpandawarrior.threatwatch.core.network.BackendControls
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class TapWarAttackTest {
    @Test
    fun `the app's switch and the server agree after every reply was lost`() {
        LiveServer().use { server ->
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val cache = SubscriptionCache()
            val errors = SubscriptionErrorSink { _, _ -> }
            val repository = SubscriptionRepositoryImpl(server.api, cache, errors, scope)
            val controls = SubscriptionControlsImpl(PauseCoordinator(repository, cache, scope), repository, scope)
            val before = runBlocking { server.api.getSubscriptions(limit = 50).items.associate { it.id to it.isPaused } }

            val run = runBlocking { TapWarAttack(server.api, controls, repository, server.backend).play() }

            assertEquals(AttackOutcome.Held, run.verdict.outcome, run.verdict.toString())
            assertEquals(run.facts[1], run.facts[2])
            assertEquals(false, server.backend.config.value.loseReplies)
            // Put back: every switch is where it was.
            assertEquals(before, runBlocking { server.api.getSubscriptions(limit = 50).items.associate { it.id to it.isPaused } })
            scope.cancel()
        }
    }

    @Test
    fun `a switch that believes itself is reported as got through`() {
        LiveServer().use { server ->
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val cache = SubscriptionCache()
            val repository = SubscriptionRepositoryImpl(server.api, cache, { _, _ -> }, scope)
            // Shows every tap and sends none of them.
            val stubborn =
                object : io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionControls by FakeSubscriptionControls() {
                    override val pauseStates = kotlinx.coroutines.flow.MutableStateFlow(emptyMap<String, PauseUiState>())

                    override fun setPaused(
                        id: String,
                        paused: Boolean,
                    ) {
                        pauseStates.value = mapOf(id to PauseUiState(desired = paused, confirmed = paused, syncing = false))
                    }

                    override fun sendPaused(
                        id: String,
                        paused: Boolean,
                    ) = setPaused(id, paused)
                }

            val run = runBlocking { TapWarAttack(server.api, stubborn, repository, server.backend, 100.milliseconds, 1.seconds).play() }

            assertEquals(AttackOutcome.GotThrough, run.verdict.outcome, run.verdict.toString())
            scope.cancel()
        }
    }

    @Test
    fun `with no reply lost there is no pressure to test`() {
        LiveServer().use { server ->
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val cache = SubscriptionCache()
            val repository = SubscriptionRepositoryImpl(server.api, cache, { _, _ -> }, scope)
            val controls = SubscriptionControlsImpl(PauseCoordinator(repository, cache, scope), repository, scope)
            val keeping =
                object : BackendControls by server.backend {
                    override fun update(transform: (BackendConfig) -> BackendConfig) =
                        server.backend.update { transform(it).copy(loseReplies = false) }
                }

            val run = runBlocking { TapWarAttack(server.api, controls, repository, keeping, 100.milliseconds, 5.seconds).play() }

            assertEquals(AttackOutcome.NotTested, run.verdict.outcome, run.verdict.toString())
            scope.cancel()
        }
    }
}
