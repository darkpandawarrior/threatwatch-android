package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import io.github.darkpandawarrior.threatwatch.core.network.BackendConfig
import io.github.darkpandawarrior.threatwatch.core.network.FailureMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AttackLabTest {
    private val settings = BackendConfig(latencyMs = 900, failureMode = FailureMode.ServerError)
    private val info = AttackInfo("a", "A", "does", "why", "Defence", "DefenceTest")

    private fun attack(body: suspend kotlinx.coroutines.flow.FlowCollector<AttackEvent>.() -> Unit) =
        object : Attack {
            override val order = 1
            override val info = this@AttackLabTest.info

            override fun run(seed: Long) = flow(body)
        }

    @Test
    fun `nothing is run against a backend that is not the server inside the app`() =
        runTest {
            var ran = false
            val lab = AttackLab(emptySet(), SettingsBackend(isFake = false))

            val events = lab.run(attack { ran = true }, seed = 1).toList()

            assertTrue(!ran)
            assertEquals(AttackOutcome.NotTested, (events.single() as AttackEvent.Judged).verdict.outcome)
        }

    @Test
    fun `an attack starts without the console's faults and the settings come back after it fails`() =
        runTest {
            val backend = SettingsBackend().apply { config.value = settings }
            var seen: BackendConfig? = null

            val events =
                AttackLab(emptySet(), backend)
                    .run(
                        attack {
                            seen = backend.config.value
                            backend.update { it.copy(failureMode = FailureMode.Offline) }
                            error("boom")
                        },
                        seed = 1,
                    ).toList()

            assertEquals(settings.quiet(), seen)
            assertEquals(settings, backend.config.value)
            assertEquals(AttackOutcome.NotTested, (events.single() as AttackEvent.Judged).verdict.outcome)
        }

    @Test
    fun `the settings come back after a cancel`() =
        runTest {
            val backend = SettingsBackend().apply { config.value = settings }
            val started = CompletableDeferred<Unit>()
            val run =
                launch {
                    AttackLab(emptySet(), backend)
                        .run(
                            attack {
                                started.complete(Unit)
                                awaitCancellation()
                            },
                            seed = 1,
                        ).collect { }
                }
            started.await()
            run.cancelAndJoin()

            assertEquals(settings, backend.config.value)
        }

    @Test
    fun `shots that only the end can judge fall the way the verdict does`() {
        val pending = CardState(info).on(AttackEvent.Shot(null)).on(AttackEvent.Shot(null))

        assertEquals(2, pending.waiting)
        assertNull(pending.verdict)
        assertEquals(2, pending.on(verdict(true)).bounced)
        assertEquals(2, pending.on(verdict(false)).landed)
        assertEquals(0, pending.on(notTested("no")).shots)
    }
}
