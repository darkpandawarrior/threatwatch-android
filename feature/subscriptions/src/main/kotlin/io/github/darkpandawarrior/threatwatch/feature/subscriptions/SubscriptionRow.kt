package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.CheckPulse
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.DrainBar
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.TickingText
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.TimeLeft
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.drainFraction
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.previousFire
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.pressScale
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.shake
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.GuardAsleep
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.GuardWakes
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThreatColors
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The guard on a row: asleep on a paused one, waking on one just switched on, or not there. */
enum class RowGuard { None, Asleep, Waking }

/**
 * One subscription: its name and switch, what it watches, and what it is doing now. Scheduled ones count down to the
 * next alert, realtime ones beat with the live check, paused ones say nobody is watching. TalkBack gets "Delete" and
 * "Pause/Resume" as custom actions, since it cannot swipe, and nothing that ticks.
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
    guard: RowGuard = RowGuard.None,
    categoryLabels: Map<String, String> = emptyMap(),
    clockNow: () -> Instant = { now },
    lastCheckAt: Instant? = null,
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
        color = MaterialTheme.colorScheme.surfaceContainer,
        interactionSource = interaction,
    ) {
        Column(Modifier.padding(DesignTokens.Spacing.l), verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    subscription.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(DesignTokens.Spacing.xs))
                PauseSwitch(
                    paused = paused,
                    syncing = pause?.syncing == true,
                    name = subscription.name,
                    onPausedChange = onPausedChange,
                )
            }
            // Three values at most, and never cut: a line cap would drop the "+N" behind a long section name.
            Text(
                watchedLine(subscription.filters, categoryLabels),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // The guard follows the switch at once; the words under him follow what the server is being told.
            when (guard) {
                RowGuard.Asleep -> GuardAsleep(Modifier.height(SCENE_HEIGHT), description = null)
                RowGuard.Waking -> GuardWakes(Modifier.height(SCENE_HEIGHT), description = null)
                RowGuard.None -> Unit
            }
            when {
                paused ->
                    Text(stringResource(R.string.subs_nobody_watching), style = MaterialTheme.typography.bodyMedium, color = ThreatColors.warning)
                subscription.cadence == Cadence.Realtime -> AsItHappens(lastCheckAt, clockNow)
                else -> NextAlert(subscription, now, clockNow)
            }
            ScheduleLine(subscription, paused, now)
        }
    }
}

/** A realtime card: a trace that beats with each answered check, and how long ago that was. */
@Composable
private fun AsItHappens(
    lastCheckAt: Instant?,
    clockNow: () -> Instant,
) {
    Text(stringResource(R.string.subs_as_it_happens), style = MaterialTheme.typography.headlineSmall)
    CheckPulse(lastCheckAt, Modifier.testTag("check-pulse"))
    if (lastCheckAt == null) return
    val seconds = stringResource(R.string.subs_checked_seconds)
    val minutes = stringResource(R.string.subs_checked_minutes)
    val time = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault()) }
    TickingText(
        sample = seconds.format(SECONDS_PER_MINUTE),
        style = MaterialTheme.typography.bodySmall,
        description = stringResource(R.string.subs_last_check, time.format(lastCheckAt)),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        val since = Duration.between(lastCheckAt, clockNow()).seconds.coerceAtLeast(0)
        if (since < SECONDS_PER_MINUTE) seconds.format(since) else minutes.format(since / SECONDS_PER_MINUTE)
    }
}

/** The largest thing on a scheduled card: the time left, and a bar draining to the next fire. */
@Composable
private fun NextAlert(
    subscription: Subscription,
    now: Instant,
    clockNow: () -> Instant,
) {
    val next = subscription.nextFireAt?.takeIf { it.isAfter(now) } ?: return
    val inDays = stringResource(R.string.subs_countdown_days)
    val days = TimeLeft.until(now, next).days
    val words = { left: TimeLeft -> if (left.days > 0) inDays.format(left.days, left.clock()) else left.clock() }
    TickingText(
        sample = words(TimeLeft(days, 0, 0, 0)),
        style = MaterialTheme.typography.headlineMedium,
        // The line under it already says how long, without ticking at a screen reader.
        description = null,
        modifier = Modifier.testTag("countdown"),
    ) { words(TimeLeft.until(clockNow(), next)) }
    val previous = remember(next, subscription.cadence, subscription.timezone) { previousFire(next, subscription.cadence, subscription.timezone) }
    if (previous != null) {
        DrainBar({ drainFraction(clockNow(), previous, next) }, Modifier.testTag("drain"))
    }
}

/** The schedule, its zone and how long until it fires. Never cut short: at large text it takes more lines. */
@Composable
private fun ScheduleLine(
    subscription: Subscription,
    paused: Boolean,
    now: Instant,
) {
    val cadence = cadenceText(subscription.cadence, subscription.timezone)
    val status = fireStatus(subscription, paused, now)
    Text(
        if (status == null) cadence else stringResource(R.string.subs_schedule_status, cadence, status),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private val SCENE_HEIGHT = 80.dp
private const val SECONDS_PER_MINUTE = 60L

/** The one row that was just paused or resumed, for the moment the guard shows which. */
data class TransientMini(
    val id: String,
    val paused: Boolean,
    val seq: Int,
)
