package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.DialDot
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.DialMath
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.TickingText
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.TimeLeft
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.WatchDial
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.sectionColor
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * The watch dial over the feed, with the listed stories on it and the countdown to the next alert under it. Without
 * a next alert, the mark and the countdown are left out. [onPick] is told the story the dial's hand was taken to.
 */
@Composable
internal fun FeedDial(
    stories: List<StoryCard>,
    nextAlertAt: Instant?,
    now: () -> Instant,
    zone: ZoneId,
    offline: Boolean,
    onPick: (String) -> Unit,
) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val neutral = MaterialTheme.colorScheme.onSurfaceVariant
    val dots = remember(stories, dark, neutral) { stories.map { DialDot(it.activityKey, it.publishedAt, sectionColor(it.sectionLabel, dark) ?: neutral, it.title) } }
    val at = remember(stories, nextAlertAt) { now() }
    val alert = nextAlertAt?.takeIf { it.isAfter(at) }
    val alertTime =
        alert?.let {
            val style = if (DialMath.markable(it, at)) DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) else DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            style.withZone(zone).format(it)
        }
    val alertSentence = alertTime?.let { stringResource(R.string.feed_next_alert_at, it) }
    val count = dots.count { DialMath.onFace(it.at, at) }
    val summary = listOfNotNull(pluralStringResource(R.plurals.feed_dial_summary, count, count), alertSentence).joinToString(" ")
    val window = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // Text this large needs the room: with the dial on top, no story shows on the first screen.
        if (LocalDensity.current.fontScale <= SCENE_FONT_SCALE) {
            WatchDial(
                dots = dots,
                now = now,
                zone = zone,
                description = summary,
                modifier = Modifier.fillMaxWidth().height(min(DIAL_HEIGHT, window * DIAL_SHARE)),
                nextAlertAt = alert,
                offline = offline,
                // With no story on the face there is nothing to point at.
                onPick = onPick.takeIf { count > 0 },
            )
        }
        if (alert != null) NextAlert(alert, now, at, alertSentence.orEmpty())
    }
}

@Composable
private fun NextAlert(
    alert: Instant,
    now: () -> Instant,
    at: Instant,
    sentence: String,
) {
    val countdown = stringResource(R.string.feed_next_alert_in)
    val inDays = stringResource(R.string.feed_next_alert_in_days)
    val due = stringResource(R.string.feed_next_alert_due)
    val days = Duration.between(at, alert).toDays()
    val line = { left: TimeLeft ->
        when {
            left.days > 0 -> inDays.format(left.days, left.clock())
            left == TimeLeft(0, 0, 0, 0) -> due
            else -> countdown.format(left.clock())
        }
    }
    TickingText(
        sample = line(TimeLeft(days, 0, 0, 0)).takeIf { days > 0 } ?: countdown.format("00:00:00"),
        style = MaterialTheme.typography.labelLarge,
        description = sentence,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = DesignTokens.Spacing.screen).padding(bottom = DesignTokens.Spacing.xs).testTag("next-alert"),
    ) { line(TimeLeft.until(now(), alert)) }
}

/** The dial takes under two fifths of the window, so the lead story shows without scrolling. */
private val DIAL_HEIGHT = 231.dp
private const val DIAL_SHARE = 0.27f
