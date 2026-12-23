package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import io.github.darkpandawarrior.threatwatch.core.security.PushTarget
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ForgedAlertAttackTest {
    @Test
    fun `the app's parsers open none of the forgeries, whatever the seed`() =
        runBlocking {
            listOf(1L, 7L, 4711L, 999_999L).forEach { seed ->
                val run = ForgedAlertAttack().play(seed)

                assertEquals(AttackOutcome.Held, run.verdict.outcome, "seed $seed: ${run.verdict}")
                assertEquals(200, run.card.bounced)
            }
        }

    @Test
    fun `a parser that takes any link of ours is reported as got through`() =
        runBlocking {
            val run = ForgedAlertAttack({ it.dataString?.takeIf { link -> link.startsWith("threatwatch:") } ?: it.extras }, { it }).play()

            assertEquals(AttackOutcome.GotThrough, run.verdict.outcome, run.verdict.toString())
            assertEquals(run.facts[1].toInt(), run.card.landed)
        }

    @Test
    fun `a parser that throws is reported as got through`() =
        runBlocking {
            // Reads a link or a subscription id, and falls over on an intent that carries neither.
            val run = ForgedAlertAttack({ it.dataString ?: checkNotNull(it.getStringExtra(PushTarget.KEY_SUBSCRIPTION_ID)) }, { it }).play()

            assertEquals(AttackOutcome.GotThrough, run.verdict.outcome, run.verdict.toString())
            assertNotEquals("0", run.facts[2])
        }

    @Test
    fun `a parser that never reads extras proves nothing about forged extras`() =
        runBlocking {
            val run = ForgedAlertAttack({ it.dataString }, { it }).play()

            assertEquals(AttackOutcome.NotTested, run.verdict.outcome)
        }

    @Test
    fun `a parser that opens nothing at all proves nothing`() =
        runBlocking {
            val run = ForgedAlertAttack({ null }, { null }).play()

            assertEquals(AttackOutcome.NotTested, run.verdict.outcome)
        }
}
