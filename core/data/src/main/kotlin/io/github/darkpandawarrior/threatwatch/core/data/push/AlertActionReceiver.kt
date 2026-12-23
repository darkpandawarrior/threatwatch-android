package io.github.darkpandawarrior.threatwatch.core.data.push

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.annotation.StringRes
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.darkpandawarrior.threatwatch.core.data.R
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.network.auth.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

/** What the alert says after one of its actions was tapped, and whether it still offers them. */
internal enum class PauseStatus(
    @StringRes val text: Int,
    val offersPause: Boolean,
) {
    Pausing(R.string.alert_pausing, false),
    Paused(R.string.alert_paused, false),
    Failed(R.string.alert_pause_failed, true),
    Unconfirmed(R.string.alert_pause_unconfirmed, true),
    Locked(R.string.alert_pause_locked, true),
    RemindLocked(R.string.alert_remind_locked, true),
}

/**
 * The alert's "Pause subscription" and "Remind me in 1 hour" actions. Not exported, reached only through the
 * immutable PendingIntents [AlertNotifier] builds, and it starts no activity. The work is in [PauseFromAlert].
 */
@AndroidEntryPoint
class AlertActionReceiver : BroadcastReceiver() {
    @Inject lateinit var pause: PauseFromAlert

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val pending = goAsync()
        pause.start(intent) { pending.finish() }
    }

    internal companion object {
        const val ACTION_PAUSE = "io.github.darkpandawarrior.threatwatch.action.PAUSE_SUBSCRIPTION"
        const val ACTION_REMIND = "io.github.darkpandawarrior.threatwatch.action.REMIND_ALERT"
    }
}

/**
 * Pauses through [SubscriptionControls], so the rules for rapid taps still hold, and writes the result back
 * onto the alert. It does not collect `pauseEvents`, which has one consumer (the subscriptions list). The reminder
 * comes this way too, so that it is under the same unlock rule.
 */
@Singleton
class PauseFromAlert
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val controls: SubscriptionControls,
        private val notifier: AlertNotifier,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        /** [done] always runs, so the broadcast is always finished. */
        fun start(
            intent: Intent,
            done: () -> Unit,
        ) {
            scope.launch {
                try {
                    handle(intent)
                } finally {
                    done()
                }
            }
        }

        private suspend fun handle(intent: Intent) {
            val remind = intent.action == AlertActionReceiver.ACTION_REMIND
            if (!remind && intent.action != AlertActionReceiver.ACTION_PAUSE) return
            val target = AlertLinks.fromUri(intent.dataString) ?: return
            if (lockedBelowApi31()) {
                notifier.showPauseStatus(target, if (remind) PauseStatus.RemindLocked else PauseStatus.Locked)
                return
            }
            if (remind) {
                notifier.remindLater(target)
                return
            }
            notifier.showPauseStatus(target, PauseStatus.Pausing)
            notifier.showPauseStatus(target, pause(target))
        }

        private suspend fun pause(target: AlertTarget): PauseStatus {
            // An alert arriving suggests the subscription is active, so a copy here that says paused is not the answer.
            controls.sendPaused(target.subscriptionId, true)
            val settled =
                withTimeoutOrNull(WAIT) {
                    controls.pauseStates.mapNotNull { it[target.subscriptionId] }.first { !it.syncing }
                }
            return when {
                settled == null || settled.unverified -> PauseStatus.Unconfirmed
                settled.lastError != null || !settled.confirmed -> PauseStatus.Failed
                else -> PauseStatus.Paused
            }
        }

        /** From API 31 the system unlocks before it sends the action; before that the check has to be ours. */
        private fun lockedBelowApi31(): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S &&
                context.getSystemService(KeyguardManager::class.java).isDeviceLocked

        private companion object {
            /** A broadcast has about ten seconds in all, process start included. */
            val WAIT = 8.seconds
        }
    }
