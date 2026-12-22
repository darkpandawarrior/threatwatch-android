package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.TagChip
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.PulseDot
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.pressScale
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.shake
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.GuardAsleep
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.GuardWakes
import io.github.darkpandawarrior.threatwatch.core.domain.CadenceFormatter
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.domain.RelativeTime
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import java.time.Instant

/**
 * One subscription: name, cadence in words, a one-line strip of filter counts and the live countdown, and the
 * pause switch. Realtime rows carry a pulsing dot that freezes while paused. Dense on purpose (three rows fit a
 * phone screen). TalkBack gets "Delete" and "Pause/Resume" as custom actions, since it cannot swipe.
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
                Text(
                    CadenceFormatter.summary(subscription.cadence, subscription.timezone),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                MetaLine(subscription, paused, now, transientMini)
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

/** Filter-count chips (at most two, then "+n") and the countdown, all on one line. */
@Composable
private fun MetaLine(
    subscription: Subscription,
    paused: Boolean,
    now: Instant,
    transientMini: TransientMini?,
) {
    val used = remember(subscription.filters) { FilterField.entries.filter { subscription.filters[it].isNotEmpty() } }
    // A flow, so at 200% font the status drops under the chips instead of being cut to "Fir". The row keeps the mini's
    // height whether or not it shows, so the toggle never makes the list jump.
    FlowRow(
        Modifier.heightIn(min = MINI_SLOT),
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        used.take(MAX_CHIPS).forEach { field -> TagChip("${field.label()} ${subscription.filters[field].size}") }
        if (used.size > MAX_CHIPS) TagChip("+${used.size - MAX_CHIPS}")
        Spacer(Modifier.weight(1f))
        if (transientMini != null) {
            // The toggled row shows the guard dozing or waking in the status slot for a moment; the list allows one at a time.
            if (transientMini.paused) GuardAsleep(compact = true, description = null) else GuardWakes(compact = true, description = null)
            return@FlowRow
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (subscription.cadence is Cadence.Realtime) {
                // The live dot sits with the status text, so every row's title starts at the same x. A paused one stops pulsing.
                CompositionLocalProvider(LocalReducedMotion provides (LocalReducedMotion.current || paused)) {
                    PulseDot(color = if (paused) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary)
                }
            }
            Text(
                RelativeTime.untilFire(now, subscription.nextFireAt, paused),
                style = MaterialTheme.typography.labelMedium,
                color = if (paused) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                maxLines = 1,
                modifier = Modifier.padding(start = DesignTokens.Spacing.xs),
            )
        }
    }
}

private const val MAX_CHIPS = 2
private val MINI_SLOT = 32.dp

/** The one row that briefly shows a pause or resume sketch: which direction the toggle went. */
data class TransientMini(
    val id: String,
    val paused: Boolean,
    val seq: Int,
)
