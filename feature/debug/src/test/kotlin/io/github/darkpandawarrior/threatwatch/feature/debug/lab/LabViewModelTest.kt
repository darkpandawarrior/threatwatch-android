package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import io.github.darkpandawarrior.threatwatch.core.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LabViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private fun attack(
        at: Int,
        body: suspend FlowCollector<AttackEvent>.() -> Unit,
    ) = object : Attack {
        override val order = at
        override val info = AttackInfo("a$at", "Attack $at", "does", "why", "Defence", "DefenceTest")

        override fun run(seed: Long) = flow(body)
    }

    private fun model(vararg attacks: Attack) = LabViewModel(AttackLab(attacks.toSet(), SettingsBackend()))

    @Test
    fun `everything runs in order with one seed, and the report says what happened`() =
        runTest(main.testDispatcher) {
            val model =
                model(
                    attack(2) {
                        emit(AttackEvent.Shot(landed = true))
                        emit(verdict(false, Fact("1", "got out")))
                    },
                    attack(1) {
                        emit(AttackEvent.Shot(landed = false))
                        emit(verdict(true, Fact("0", "got out"), note = "All refused."))
                    },
                )

            model.runAll()
            advanceUntilIdle()

            val state = model.state.value
            assertEquals(listOf("a1", "a2"), state.cards.map { it.info.id })
            assertEquals(1, state.count(AttackOutcome.Held))
            assertEquals(1, state.count(AttackOutcome.GotThrough))
            assertEquals(1, state.cards.map { it.seed }.distinct().size)
            assertFalse(state.running)

            val report = labReport(state, "app 1.0", listOf("A rooted phone." to "attestation."))
            listOf(
                "Build: app 1.0",
                "Held 1, got through 1, not tested 0",
                "HELD, seed ${state.cards[0].seed}",
                "GOT THROUGH",
                "got out: 1",
                "All refused.",
                "- A rooted phone. Would stop it: attestation.",
            ).forEach { assertTrue(it in report, "missing \"$it\" in:\n$report") }
        }

    @Test
    fun `stop leaves no verdict and no run going, and a second launch waits for the first`() =
        runTest(main.testDispatcher) {
            var starts = 0
            val model =
                model(
                    attack(1) {
                        starts++
                        emit(AttackEvent.Shot(landed = null))
                        awaitCancellation()
                    },
                )

            model.run("a1")
            model.run("a1")
            advanceUntilIdle()
            assertEquals(1, starts)
            assertTrue(model.state.value.running)

            model.stop()
            advanceUntilIdle()

            val card = model.state.value.cards.single()
            assertFalse(card.running)
            assertNull(card.verdict)
            assertEquals(0, card.shots)
        }
}
