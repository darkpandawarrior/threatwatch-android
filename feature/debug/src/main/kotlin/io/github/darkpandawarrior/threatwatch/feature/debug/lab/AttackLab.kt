package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import io.github.darkpandawarrior.threatwatch.core.network.BackendConfig
import io.github.darkpandawarrior.threatwatch.core.network.BackendControls
import io.github.darkpandawarrior.threatwatch.core.network.FailureMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

/**
 * Runs attacks. Around every run: nothing happens unless the backend is the server inside the app, the faults the
 * debug console had set are taken off so that each attack brings its own, and the settings are put back afterwards,
 * also after a failure or a cancel. A process that dies starts with the server's default settings again.
 */
class AttackLab
    @Inject
    constructor(
        attacks: Set<@JvmSuppressWildcards Attack>,
        private val backend: BackendControls,
    ) {
        val attacks: List<Attack> = attacks.sortedWith(compareBy({ it.order }, { it.info.id }))

        fun run(
            attack: Attack,
            seed: Long,
        ): Flow<AttackEvent> =
            flow {
                if (!backend.isFake) {
                    emit(notTested("Only the server inside the app is attacked. ${attack.info.test} covers this."))
                    return@flow
                }
                val before = backend.config.value
                backend.update { it.quiet() }
                try {
                    emitAll(
                        attack.run(seed).catch { e ->
                            emit(notTested("The run itself stopped with ${e.javaClass.simpleName}. ${attack.info.test} covers this."))
                        },
                    )
                } finally {
                    backend.unplant()
                    // Only the faults it took off: a setting changed on the Tools page during the run stays changed.
                    backend.update { it.copy(latencyMs = before.latencyMs, failureMode = before.failureMode, loseReplies = before.loseReplies) }
                }
            }
    }

/** No latency and no fault. */
internal fun BackendConfig.quiet() = copy(latencyMs = 0, failureMode = FailureMode.None, loseReplies = false)
