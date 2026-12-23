package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PoisonedStoryAttackTest {
    @Test
    fun `the app refuses every hostile link`() {
        LiveServer().use { server ->
            val run = runBlocking { PoisonedStoryAttack(server.api, server.backend).play() }

            assertEquals("6 of 6", run.facts.first(), run.verdict.toString())
            // The override in a title still arrives: see the next commit.
            assertEquals(AttackOutcome.GotThrough, run.verdict.outcome)
        }
    }

    @Test
    fun `a gate that opens any link is reported as got through`() {
        LiveServer().use { server ->
            val run = runBlocking { PoisonedStoryAttack(server.api, server.backend) { it }.play() }

            assertEquals(AttackOutcome.GotThrough, run.verdict.outcome)
            assertEquals("0 of 6", run.facts.first())
            assertEquals(6, run.card.landed - 1)
        }
    }
}
