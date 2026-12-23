package io.github.darkpandawarrior.threatwatch.feature.story

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.ShieldDeflect
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.TlpColors
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.insight.EntityField
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Watch
import io.github.darkpandawarrior.threatwatch.core.domain.insight.toWatch
import io.github.darkpandawarrior.threatwatch.core.domain.insight.valuesOf
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.security.ExternalLinks
import io.github.darkpandawarrior.threatwatch.core.security.TlpSharing
import io.github.darkpandawarrior.threatwatch.core.security.tlpSharing

/**
 * Listen and Share for one story, with a small player while it is being read. [story] is `null` while it
 * loads. Both actions follow the story's TLP marking and say why when they are off. Get the [narrator] from
 * [rememberStoryNarrator].
 */
@Composable
fun StoryActionsBar(
    story: Story?,
    narrator: StoryNarrator,
    modifier: Modifier = Modifier,
    onWatch: ((Watch) -> Unit)? = null,
) {
    val context = LocalContext.current
    var confirming by rememberSaveable { mutableStateOf(false) }
    val sharing = tlpSharing(story?.tlp)
    val canListen = story != null && sharing == TlpSharing.Open
    val phase = narrator.phase
    val noVoice = narrator.problem == SpeechProblem.NoEngine || narrator.problem == SpeechProblem.NoOfflineVoice

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
        ) {
            val actors = story?.valuesOf(EntityField.Actor).orEmpty()
            if (onWatch != null && actors.isNotEmpty()) {
                Button(
                    onClick = { onWatch(watchActors(actors)) },
                    modifier = Modifier.heightIn(min = TOUCH_TARGET),
                ) { Text(stringResource(R.string.actions_watch)) }
            }
            OutlinedButton(
                onClick = {
                    if (story == null) return@OutlinedButton
                    val offer = shareOffer(story) ?: return@OutlinedButton
                    if (offer.asksFirst) confirming = true else share(context, story)
                },
                enabled = story != null && shareOffer(story) != null,
                modifier = Modifier.heightIn(min = TOUCH_TARGET),
            ) { ButtonLabel(Icons.Filled.Share, R.string.actions_share) }
            // Gone for a report that may not be read aloud, with nothing said about it. Shown, off, while loading.
            if (phase == NarrationPhase.Idle && (story == null || canListen)) {
                TextButton(
                    onClick = { story?.let(narrator::play) },
                    enabled = canListen && !noVoice,
                    modifier = Modifier.heightIn(min = TOUCH_TARGET),
                ) { ButtonLabel(Icons.Filled.PlayArrow, R.string.actions_listen) }
            }
        }

        if (phase != NarrationPhase.Idle && story != null) StoryPlayer(story, narrator)

        if (story == null) {
            Reason(stringResource(R.string.actions_loading))
        } else {
            val marking = TlpColors.label(story.tlp)
            if (sharing == TlpSharing.Blocked) ShareBlocked(stringResource(R.string.actions_share_blocked, marking))
        }
        narrator.problem?.let { Reason(stringResource(it.message()), Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
    }

    if (confirming && story != null && sharing != TlpSharing.Blocked) {
        ShareConfirmation(
            marking = TlpColors.label(story.tlp),
            sharing = sharing,
            onConfirm = {
                confirming = false
                share(context, story)
            },
            onDismiss = { confirming = false },
        )
    }
}

/** A subscription to the actors this story names; nothing is saved until the editor is saved. */
private fun watchActors(actors: List<String>): Watch =
    FeedQuery(filters = FeedFilters(entities = SubscriptionFilters().with(FilterField.Actors, actors))).toWatch(emptyMap())

/** Why sharing is off, with the guard holding the shield. He gives way to large text and short windows. */
@Composable
private fun ShareBlocked(reason: String) {
    val density = LocalDensity.current
    val tall = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } >= SHORT_WINDOW
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m)) {
        if (tall && density.fontScale < HIDE_FONT_SCALE) {
            ShieldDeflect(Modifier.size(SHIELD_WIDTH, SHIELD_HEIGHT), compact = true, description = null)
        }
        Reason(reason, Modifier.weight(1f))
    }
}

@Composable
private fun StoryPlayer(
    story: Story,
    narrator: StoryNarrator,
) {
    val playing = narrator.phase == NarrationPhase.Playing
    val preparing = narrator.phase == NarrationPhase.Preparing
    Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
        Text(
            if (preparing) {
                stringResource(R.string.actions_preparing)
            } else {
                stringResource(R.string.actions_progress, narrator.position + 1, narrator.length)
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = { if (playing) narrator.pause() else narrator.play(story) },
                enabled = !preparing,
                modifier = Modifier.heightIn(min = TOUCH_TARGET),
            ) { Text(stringResource(if (playing) R.string.actions_pause else R.string.actions_play)) }
            TextButton(onClick = narrator::stop, modifier = Modifier.heightIn(min = TOUCH_TARGET)) {
                Text(stringResource(R.string.actions_stop))
            }
            // One row of their own, so large text moves the three speeds to the next line together.
            Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
                SPEEDS.forEach { (rate, label) ->
                    val text = stringResource(label)
                    val description = stringResource(R.string.actions_speed_description, text)
                    FilterChip(
                        selected = narrator.speed == rate,
                        onClick = { narrator.changeSpeed(rate) },
                        label = { Text(text) },
                        modifier = Modifier.heightIn(min = TOUCH_TARGET).semantics { contentDescription = description },
                    )
                }
            }
        }
    }
}

@Composable
private fun ButtonLabel(
    icon: ImageVector,
    @StringRes label: Int,
) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
    Text(stringResource(label), Modifier.padding(start = ButtonDefaults.IconSpacing))
}

@Composable
private fun Reason(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ShareConfirmation(
    marking: String,
    sharing: TlpSharing,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val audience =
        if (sharing == TlpSharing.OrganisationOnly) R.string.actions_audience_organisation else R.string.actions_audience_clients
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.actions_share_confirm_title, marking)) },
        text = { Text(stringResource(audience)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.actions_share)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.actions_cancel)) } },
    )
}

private fun SpeechProblem.message(): Int =
    when (this) {
        SpeechProblem.NoEngine -> R.string.actions_no_engine
        SpeechProblem.NoOfflineVoice -> R.string.actions_no_voice
        SpeechProblem.AudioBusy -> R.string.actions_audio_busy
        SpeechProblem.Failed -> R.string.actions_speech_failed
    }

/** What the Share button may do with a story. */
internal data class ShareOffer(
    val asksFirst: Boolean,
)

/** Null when the marking does not allow sharing from this app. */
internal fun shareOffer(story: Story): ShareOffer? =
    when (tlpSharing(story.tlp)) {
        TlpSharing.Open -> ShareOffer(asksFirst = false)
        TlpSharing.OrganisationAndClients, TlpSharing.OrganisationOnly -> ShareOffer(asksFirst = true)
        TlpSharing.Blocked -> null
    }

/** Marking, title and a safe source link. The report itself never leaves the app. */
internal fun shareText(story: Story): String =
    listOfNotNull(TlpColors.label(story.tlp), story.title, ExternalLinks.sanitize(story.sourceUrl)).joinToString("\n")

private fun share(
    context: Context,
    story: Story,
) {
    val send =
        Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, shareText(story))
            .putExtra(Intent.EXTRA_SUBJECT, story.title)
            // The share sheet shows it as a preview from Android 10; older versions ignore it.
            .putExtra(Intent.EXTRA_TITLE, story.title)
    val chooser = Intent.createChooser(send, null)
    if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(chooser)
}

private val SPEEDS = listOf(1f to R.string.actions_speed_normal, 1.25f to R.string.actions_speed_faster, 1.5f to R.string.actions_speed_fastest)

private val TOUCH_TARGET = 48.dp
private val SHIELD_WIDTH = 180.dp
private val SHIELD_HEIGHT = 80.dp
private val SHORT_WINDOW = 600.dp
private const val HIDE_FONT_SCALE = 2f
