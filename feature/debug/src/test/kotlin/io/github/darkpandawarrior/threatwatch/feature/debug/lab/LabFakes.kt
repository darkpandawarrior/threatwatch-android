package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import io.github.darkpandawarrior.threatwatch.core.network.BackendConfig
import io.github.darkpandawarrior.threatwatch.core.network.BackendControls
import io.github.darkpandawarrior.threatwatch.core.network.NetworkFactory
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.auth.AuthInterceptor
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionFlagStore
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import io.github.darkpandawarrior.threatwatch.core.network.auth.TokenAuthenticator
import io.github.darkpandawarrior.threatwatch.core.network.BaseUrlInterceptor
import io.github.darkpandawarrior.threatwatch.core.networkfake.FakeBackend
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient

/** The server inside the app and the app's own HTTP stack in front of it, as the fake flavor wires them. */
internal class LiveServer : AutoCloseable {
    val backend = FakeBackend()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val session =
        SessionManager(
            backend,
            object : SessionFlagStore {
                override val signedOut = MutableStateFlow(false)

                override suspend fun setSignedOut(value: Boolean) {
                    signedOut.value = value
                }
            },
            scope,
        )
    val client: OkHttpClient =
        NetworkFactory.okHttpClient(
            BaseUrlInterceptor(backend),
            AuthInterceptor(session),
            TokenAuthenticator(session),
            logToConsole = false,
        )
    val api: ThreatWatchApi = NetworkFactory.api(client)

    init {
        backend.update { it.quiet() }
    }

    override fun close() {
        client.dispatcher.cancelAll()
        scope.cancel()
        backend.shutdown()
    }
}

/** A backend that only holds its settings. */
internal class SettingsBackend(override val isFake: Boolean = true) : BackendControls {
    override val config = MutableStateFlow(BackendConfig())
    override val seededPush = null

    override fun update(transform: (BackendConfig) -> BackendConfig) = config.update(transform)

    override fun expireTokenNow() = Unit

    override fun publishNow() = Unit
}

/** What one run showed, as its card counts it. */
internal class Run(
    val events: List<AttackEvent>,
    val card: CardState,
) {
    val verdict: Verdict get() = checkNotNull(card.verdict) { "the run gave no verdict: $events" }
    val facts: List<String> get() = verdict.facts.map { it.value }
}

internal suspend fun Attack.play(seed: Long = 7): Run {
    val events = withTimeout(RUN_TIMEOUT_MS) { run(seed).toList() }
    check(events.count { it is AttackEvent.Judged } == 1 && events.last() is AttackEvent.Judged) { "one verdict, last: $events" }
    return Run(events, events.fold(CardState(info)) { card, event -> card.on(event) })
}

private const val RUN_TIMEOUT_MS = 60_000L
