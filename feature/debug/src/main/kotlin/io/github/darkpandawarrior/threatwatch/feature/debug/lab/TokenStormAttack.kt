package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import io.github.darkpandawarrior.threatwatch.core.network.BackendControls
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject

/**
 * Expires the token and sends [CALLS] requests at once through the app's own client. The server counts the 401s it
 * answered and the tokens it handed out, so the number of refreshes is not the client's word for it.
 */
class TokenStormAttack
    @Inject
    constructor(
        private val api: ThreatWatchApi,
        private val backend: BackendControls,
    ) : Attack {
        override val order = 1
        override val info =
            AttackInfo(
                id = "token-storm",
                title = "Expire the token and stampede the refresh",
                does = "Expires the access token, then sends $CALLS requests at once.",
                why =
                    "Refreshes go through one lock, and a request that waited for it takes the new token instead of " +
                        "asking again. A request is retried once, so a token the server keeps refusing cannot loop.",
                defence = "SessionManager",
                test = "TokenAuthenticatorConcurrencyTest",
            )

        override fun run(seed: Long) =
            channelFlow {
                // A live token first, so that what follows is an expiry and not a first sign in.
                api.getSections()
                val before = backend.serverCounts()
                backend.expireTokenNow()
                val answered = AtomicInteger()
                coroutineScope {
                    repeat(CALLS) {
                        launch {
                            val ok =
                                try {
                                    api.getSections()
                                    true
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    false
                                }
                            if (ok) answered.incrementAndGet()
                        }
                    }
                }
                val after = backend.serverCounts()
                val refused = after.unauthorized - before.unauthorized
                val refreshes = after.tokensIssued - before.tokensIssued
                // Only these met the expired token. Which calls they were is not known, so the run judges them together.
                repeat(refused) { send(AttackEvent.Shot(landed = null)) }
                // A second refresh is one more request that got through to the token source.
                repeat(refreshes - 1) { send(AttackEvent.Shot(landed = true)) }
                val facts =
                    arrayOf(
                        Fact("$refused", "401 answers"),
                        Fact("$refreshes", if (refreshes == 1) "refresh" else "refreshes"),
                        Fact("${answered.get()} of $CALLS", "calls answered"),
                    )
                send(
                    if (refused < 2) {
                        notTested("Fewer than two requests met the expired token, so there was no stampede to coalesce.", *facts)
                    } else {
                        verdict(
                            refreshes == 1 && answered.get() == CALLS,
                            *facts,
                            note = "The client sends five requests to one host at a time, so about five met the old token.",
                        )
                    },
                )
            }

        private companion object {
            const val CALLS = 100
        }

        @Module
        @InstallIn(SingletonComponent::class)
        interface Bind {
            @Binds
            @IntoSet
            fun attack(attack: TokenStormAttack): Attack
        }
    }
