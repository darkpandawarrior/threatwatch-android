package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import io.github.darkpandawarrior.threatwatch.core.network.BaseUrlInterceptor
import io.github.darkpandawarrior.threatwatch.core.network.NetworkFactory
import io.github.darkpandawarrior.threatwatch.core.network.auth.AuthInterceptor
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals

class TokenStormAttackTest {
    @Test
    fun `the app's own client refreshes once and answers every call`() {
        LiveServer().use { server ->
            val run = runBlocking { TokenStormAttack(server.api, server.backend).play() }

            assertEquals(AttackOutcome.Held, run.verdict.outcome, run.verdict.toString())
            assertEquals("1", run.facts[1])
            assertEquals("100 of 100", run.facts[2])
            assertEquals(100, run.card.bounced)
            assertEquals(0, run.card.landed)
        }
    }

    @Test
    fun `a client that refreshes for every 401 is reported as got through`() {
        LiveServer().use { server ->
            val careless =
                NetworkFactory.hardenedBuilder(allowCleartext = true)
                    .addInterceptor(BaseUrlInterceptor(server.backend))
                    .addInterceptor(AuthInterceptor(server.session))
                    .authenticator { _, response ->
                        if (response.priorResponse != null) return@authenticator null
                        val token = runBlocking { server.backend.refresh().also { server.session.signIn(it) } }
                        response.request.newBuilder().header("Authorization", "Bearer ${token.value}").build()
                    }.build()

            val run = runBlocking { TokenStormAttack(NetworkFactory.api(careless), server.backend).play() }

            assertEquals(AttackOutcome.GotThrough, run.verdict.outcome, run.verdict.toString())
            assertEquals((run.facts[1].toInt() - 1), run.card.landed)
        }
    }
}
