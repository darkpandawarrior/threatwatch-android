package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import io.github.darkpandawarrior.threatwatch.core.data.push.AlertTitles
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.core.security.ExternalLinks
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PoisonedStoryAttackTest {
    private fun attack(
        server: LiveServer,
        openable: (String?) -> String? = ExternalLinks::sanitize,
        lines: suspend (AlertTarget) -> List<String>? = { AlertTitles(server.api, { _, _ -> }).of(it)?.lines },
    ) = PoisonedStoryAttack(server.api, server.backend, openable, lines)

    @Test
    fun `the app refuses every hostile link and reads no title out of order`() {
        LiveServer().use { server ->
            val run = runBlocking { attack(server).play() }

            assertEquals("6 of 6", run.facts.first(), run.verdict.toString())
            assertEquals(AttackOutcome.Held, run.verdict.outcome, run.verdict.toString())
            assertEquals(0, run.card.landed)
        }
    }

    @Test
    fun `a gate that opens any link is reported as got through`() {
        LiveServer().use { server ->
            val run = runBlocking { attack(server, openable = { it }).play() }

            assertEquals(AttackOutcome.GotThrough, run.verdict.outcome)
            assertEquals("0 of 6", run.facts.first())
            assertEquals(6, run.card.landed)
        }
    }

    @Test
    fun `alert lines read as the server sent them are reported as got through`() {
        LiveServer().use { server ->
            val raw: suspend (AlertTarget) -> List<String>? = { target ->
                server.api.getWindowMatches(target.subscriptionId, target.windowId, limit = 5, offset = 0).items.map { it.title }
            }

            val run = runBlocking { attack(server, lines = raw).play() }

            assertEquals(AttackOutcome.GotThrough, run.verdict.outcome, run.verdict.toString())
        }
    }

    @Test
    fun `a gate that opens nothing, the good link too, is not tested`() {
        LiveServer().use { server ->
            val run = runBlocking { attack(server, openable = { null }).play() }

            assertEquals(AttackOutcome.NotTested, run.verdict.outcome, run.verdict.toString())
        }
    }
}
