package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.network.BackendControls
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * Taps one subscription's pause switch at least [TAPS] times, fast, while the server does what it is asked and every
 * answer is lost on the way back. The answers come back [after] the app has gone quiet. Then what the switch shows is
 * compared with what the server holds, read past the app's own cache so that looking does not mend it.
 */
class TapWarAttack internal constructor(
    private val api: ThreatWatchApi,
    private val controls: SubscriptionControls,
    private val subscriptions: SubscriptionRepository,
    private val backend: BackendControls,
    /** How much longer the replies stay lost, and how long the switch then gets to agree. */
    private val after: Duration,
    private val dust: Duration,
) : Attack {
    @Inject
    constructor(
        api: ThreatWatchApi,
        controls: SubscriptionControls,
        subscriptions: SubscriptionRepository,
        backend: BackendControls,
    ) : this(api, controls, subscriptions, backend, 2.seconds, 12.seconds)

    override val order = 4
    override val info =
        AttackInfo(
            id = "tap-war",
            title = "Tap pause until the switch lies",
            does = "Taps a pause switch $TAPS times, fast, while every reply from the server is lost.",
            why =
                "One request per subscription is in flight at a time and only the last tap is sent after it. A write whose " +
                    "reply is lost is read back, and asked about again for 15 seconds; a longer outage leaves the switch until a refresh.",
            defence = "PauseCoordinator",
            test = "PauseCoordinatorTest, PauseScaleTest",
        )

    override fun run(seed: Long) =
        flow {
            val random = Random(seed)
            val all = api.getSubscriptions(limit = PAGE).items
            val target = all.firstOrNull { it.id == backend.seededPush?.subscriptionId } ?: all.firstOrNull()
            if (target == null) {
                emit(notTested("The server has no subscription to pause."))
                return@flow
            }
            val id = target.id
            val start = target.isPaused
            // As the screen does: the app has its copy before anyone taps.
            subscriptions.get(id)

            suspend fun shown(): Boolean = controls.pauseStates.value[id]?.desired ?: subscriptions.observe(id).first()?.isPaused ?: start

            suspend fun server(): Boolean? = api.getSubscriptions(limit = PAGE).items.firstOrNull { it.id == id }?.isPaused

            suspend fun quiet() = withTimeoutOrNull(QUIET) { controls.pauseStates.first { it[id]?.syncing != true } } != null

            try {
                backend.update { it.copy(loseReplies = true) }
                val lostBefore = backend.serverCounts().repliesLost
                var taps = 0
                // Past the count, until the switch shows the other value: the last tap then always asks for a change.
                while (taps < TAPS || (shown() == start && taps < MOST_TAPS)) {
                    controls.setPaused(id, !shown())
                    taps++
                    emit(AttackEvent.Shot(landed = null))
                    delay(random.nextLong(5, 25))
                }
                val settled = quiet()
                delay(after)
                backend.update { it.copy(loseReplies = false) }
                val lost = backend.serverCounts().repliesLost - lostBefore

                val clock = TimeSource.Monotonic.markNow()
                var onServer = server()
                var onSwitch = shown()
                while (onServer != onSwitch && clock.elapsedNow() < dust) {
                    delay(POLL)
                    onSwitch = shown()
                    onServer = server()
                }
                val facts = arrayOf(Fact("$taps", "taps"), Fact(word(onServer), "on the server"), Fact(word(onSwitch), "on the switch"))
                fun through(note: String) = verdict(false, *facts, note = note)
                emit(
                    when {
                        onServer == null -> notTested("The server's copy could not be read back.", *facts)
                        onServer != onSwitch -> through("The server and the switch hold different values.")
                        // The last tap asked for the other value.
                        onServer == start -> through("The last tap was lost: neither the server nor the switch has it.")
                        lost == 0 -> notTested("No reply was lost, so the switch was never under pressure.", *facts)
                        !settled -> through("They agree, but the switch was still sending after ${QUIET.inWholeSeconds} seconds.")
                        else ->
                            verdict(
                                true,
                                *facts,
                                note = "They agree. The server took $lost writes whose replies were lost.",
                            )
                    },
                )
            } finally {
                backend.update { it.copy(loseReplies = false) }
                withContext(NonCancellable) {
                    quiet()
                    // Sent even if the app's copy already says so: it can be the one that is wrong.
                    controls.sendPaused(id, start)
                    quiet()
                }
            }
        }

    private fun word(paused: Boolean?) =
        when (paused) {
            true -> "paused"
            false -> "active"
            null -> "unknown"
        }

    private companion object {
        const val TAPS = 60
        const val MOST_TAPS = 80
        const val PAGE = 50
        val QUIET = 30.seconds
        val POLL = 250.milliseconds
    }

    @Module
    @InstallIn(SingletonComponent::class)
    interface Bind {
        @Binds
        @IntoSet
        fun attack(attack: TapWarAttack): Attack
    }
}
