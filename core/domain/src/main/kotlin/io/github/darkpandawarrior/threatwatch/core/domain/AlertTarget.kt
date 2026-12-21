package io.github.darkpandawarrior.threatwatch.core.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One sent push window of one subscription: what a notification tap opens. Both ids are already validated
 * (see `AlertLinks` in `:core:data`, the only place raw extras and links are turned into one of these).
 */
data class AlertTarget(
    val subscriptionId: String,
    val windowId: String,
)

/**
 * The hand-off between where a tap lands (the activity, in any process state) and where it is acted on (the
 * navigation host). The activity [publish]es; the host collects [target], navigates, then [consume]s.
 *
 * It is a [StateFlow] on purpose: a target published before the host exists (the app was killed) is still
 * there when the host starts collecting, and once consumed it is gone, so a recomposition or a rotation
 * never navigates a second time. [consume] only clears the target it navigated for, so a newer tap that
 * arrived meanwhile is not lost.
 */
@Singleton
class AlertLinkBus
    @Inject
    constructor() {
        private val current = MutableStateFlow<AlertTarget?>(null)
        val target: StateFlow<AlertTarget?> = current.asStateFlow()

        fun publish(target: AlertTarget) {
            current.value = target
        }

        fun consume(target: AlertTarget) {
            current.compareAndSet(target, null)
        }
    }
