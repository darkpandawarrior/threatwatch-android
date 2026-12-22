package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.PulseDot
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.pressScale
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.shake
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.GuardAsleep
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.GuardWakes
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import java.time.Instant

/**
 * One subscription: name, what it watches, when it sends with the live countdown, and the pause switch.
 * Realtime rows carry a pulsing dot that freezes while paused. Dense on purpose.
 * TalkBack gets "Delete" and "Pause/Resume" as custom actions, since it cannot swipe.
 */
@Composable
fun SubscriptionRow(
    subscription: Subscription,
    pause: PauseUiState?,
    now: Instant,
    shakes: Int,
    onClick: () -> Unit,
    onPausedChange: (Boolean) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    transientMini: TransientMini? = null,
    categoryLabels: Map<String, String> = emptyMap(),
) {
    val paused = pause?.desired ?: subscription.isPaused
    val interaction = remember { MutableInteractionSource() }
    val deleteLabel = stringResource(R.string.subs_action_delete)
    val pauseLabel = stringResource(if (paused) R.string.subs_action_resume else R.string.subs_action_pause)
    Surface(
        onClick = onClick,
        modifier =
            modifier
                .fillMaxWidth()
                .shake(shakes)
                .pressScale(interaction)
                .semantics {
                    customActions =
                        listOf(
                            CustomAccessibilityAction(deleteLabel) {
                                onDelete()
                                true
                            },
                            CustomAccessibilityAction(pauseLabel) {
                                onPausedChange(!paused)
                                true
                            },
                        )
                },
        shape = DesignTokens.Shape.card,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        interactionSource = interaction,
    ) {
        Row(
            Modifier.padding(start = DesignTokens.Spacing.l, end = DesignTokens.Spacing.s, top = DesignTokens.Spacing.m, bottom = DesignTokens.Spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    subscription.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                // Three values at most, and never cut: a line cap would drop the "+N" behind a long section name.
                Text(
                    watchedLine(subscription.filters, categoryLabels),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ScheduleLine(subscription, paused, now, transientMini)
            }
            Spacer(Modifier.width(DesignTokens.Spacing.xs))
            PauseSwitch(
                paused = paused,
                syncing = pause?.syncing == true,
                name = subscription.name,
                onPausedChange = onPausedChange,
            )
        }
    }
}

/** The schedule, its zone and the countdown. Never cut short: at large text it takes more lines. */
@Composable
private fun ScheduleLine(
    subscription: Subscription,
    paused: Boolean,
    now: Instant,
    transientMini: TransientMini?,
) {
    val cadence = cadenceText(subscription.cadence, subscription.timezone)
    val status = fireStatus(subscription, paused, now)
    // The row keeps the mini's height whether or not it shows, so the toggle never makes the list jump.
    Row(Modifier.heightIn(min = MINI_SLOT), verticalAlignment = Alignment.CenterVertically) {
        if (subscription.cadence is Cadence.Realtime) {
            // A paused one stops pulsing.
            CompositionLocalProvider(LocalReducedMotion provides (LocalReducedMotion.current || paused)) {
                PulseDot(color = if (paused) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(DesignTokens.Spacing.xs))
        }
        // The toggled row shows the guard dozing or waking in place of the status for a moment; the list allows one at a time.
        Text(
            if (status == null || transientMini != null) cadence else stringResource(R.string.subs_schedule_status, cadence, status),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (transientMini != null) {
            Spacer(Modifier.width(DesignTokens.Spacing.s))
            if (transientMini.paused) GuardAsleep(compact = true, description = null) else GuardWakes(compact = true, description = null)
        }
    }
}

private val MINI_SLOT = 32.dp

/** The one row that briefly shows a pause or resume sketch: which direction the toggle went. */
data class TransientMini(
    val id: String,
    val paused: Boolean,
    val seq: Int,
)
