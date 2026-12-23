package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertNotifier
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertPoster
import io.github.darkpandawarrior.threatwatch.core.data.push.PushContent
import io.github.darkpandawarrior.threatwatch.core.network.BackendControls
import io.github.darkpandawarrior.threatwatch.core.security.PushTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Sends [PUSHES] pushes, each for its own window, through the same parse and the same poster as the messaging
 * service. Then counts what shows. Its alerts are marked by their window id and taken down again, also on the next
 * start if the process dies in between ([LabCleanup]). The cap takes down the oldest alerts first and nothing could
 * bring yours back after the process died, so it does not run while any other alert is showing. One that arrives during
 * the run can still be taken down, and the title requests queued for the lab's alerts can outlive the process.
 */
class AlertFloodAttack
    @Inject
    constructor(
        private val poster: AlertPoster,
        private val backend: BackendControls,
    ) : Attack {
        override val order = 6
        override val info =
            AttackInfo(
                id = "alert-flood",
                title = "Bury the real alert under sixty",
                does = "Sends $PUSHES pushes through the same parser and notifier as a real one.",
                why =
                    "Android drops a new notification once an app has 50 showing, so the notifier takes down the oldest " +
                        "first and never shows more than ${AlertNotifier.MAX_ALERTS}. The newest one is therefore never the one lost.",
                defence = "AlertNotifier",
                test = "AlertNotifierTest",
            )

        override fun run(seed: Long) =
            flow {
                if (poster.showing().any { !it.windowId.startsWith(LAB_WINDOWS) }) {
                    emit(notTested("Alerts of yours are showing, and the flood would take them down. Clear them and launch again."))
                    return@flow
                }
                val subscription = backend.seededPush?.subscriptionId ?: "$LAB_WINDOWS${"0".repeat(12)}"
                val pushes =
                    (1..PUSHES).mapNotNull { n ->
                        PushContent.from(
                            notificationTitle = null,
                            notificationBody = null,
                            data =
                                mapOf(
                                    PushTarget.KEY_SUBSCRIPTION_ID to subscription,
                                    PushTarget.KEY_WINDOW_ID to "$LAB_WINDOWS${n.toString().padStart(12, '0')}",
                                    PushContent.KEY_TITLE to "Attack lab $n of $PUSHES",
                                    PushContent.KEY_MATCHED_COUNT to "1",
                                ),
                        )
                    }
                try {
                    var posted = 0
                    pushes.forEach { push ->
                        if (poster.deliver(push)) {
                            posted++
                            emit(AttackEvent.Shot(landed = null))
                            // Arrival time orders the alerts, so two do not share a millisecond.
                            delay(APART_MS)
                        }
                    }
                    if (posted == 0) {
                        emit(notTested("No alert could be shown: notifications are off or you are signed out. ${info.test} covers this."))
                        return@flow
                    }
                    if (posted <= AlertNotifier.MAX_ALERTS) {
                        emit(notTested("Only $posted alerts were posted, so the cap of ${AlertNotifier.MAX_ALERTS} was never reached."))
                        return@flow
                    }
                    // notify() and cancel() are asynchronous.
                    delay(SETTLE_MS)
                    val showing = poster.showing()
                    val newest = pushes.last().target in showing
                    emit(
                        verdict(
                            showing.size <= AlertNotifier.MAX_ALERTS && newest,
                            Fact("$posted", "pushes"),
                            Fact("${showing.size}", "showing"),
                            Fact(if (newest) "yes" else "no", "newest is there"),
                            note = "The lab's alerts are removed when the run ends.",
                        ),
                    )
                } finally {
                    withContext(NonCancellable) {
                        LabCleanup(poster).run()
                    }
                }
            }.flowOn(Dispatchers.Default)

        private companion object {
            const val PUSHES = 60
            const val APART_MS = 3L
            const val SETTLE_MS = 500L
        }

        @Module
        @InstallIn(SingletonComponent::class)
        interface Bind {
            @Binds
            @IntoSet
            fun attack(attack: AlertFloodAttack): Attack
        }
    }
