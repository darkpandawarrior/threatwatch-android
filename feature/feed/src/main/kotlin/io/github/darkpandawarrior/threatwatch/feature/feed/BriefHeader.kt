package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.TlpBadge
import io.github.darkpandawarrior.threatwatch.core.domain.ask.AskSource
import io.github.darkpandawarrior.threatwatch.core.domain.ask.BriefLine
import io.github.darkpandawarrior.threatwatch.core.model.Story
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The headline Now opens with. Each sentence of the brief is its own button to the stories it came from. It keeps
 * the room of two sentences in every state, so nothing under it moves when the answer arrives; the rest opens only
 * when the reader asks. A [compact] header is a short, wide window: the sentences stand side by side.
 */
@Composable
internal fun BriefHeader(
    brief: BriefUi,
    onOpenStory: (Story) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    if (brief == BriefUi.Hidden) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    // The sentences that did not fit in their two lines.
    var cut by remember(brief) { mutableStateOf(emptySet<Int>()) }
    var picked by remember(brief) { mutableStateOf<BriefLine?>(null) }
    val stories = (brief as? BriefUi.Ready)?.stories.orEmpty()
    val written = (brief as? BriefUi.Ready)?.lines.orEmpty()
    val more = cut.isNotEmpty() || written.size > SHOWN_LINES

    fun open(line: BriefLine) {
        val named = line.storyKeys.mapNotNull(stories::get)
        if (named.size == 1) onOpenStory(named.first()) else picked = line
    }

    val headline = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall
    val next = MaterialTheme.typography.titleMedium
    // Sideways a whole story has to show under the header, so the caption's line is set tight there.
    val label = MaterialTheme.typography.labelMedium
    val small = if (compact) label.copy(lineHeight = 14.sp) else label
    val act = MaterialTheme.colorScheme.primary
    val captionLines = if (compact) 1 else 2

    @Composable
    fun sentences() {
        if (written.isEmpty()) {
            SentenceRow(plainSentence(brief), headline, maxLines = if (expanded) Int.MAX_VALUE else LINE_ROOM)
        } else {
            written.take(if (expanded) written.size else SHOWN_LINES).forEachIndexed { i, line ->
                SentenceRow(
                    line.text,
                    if (i == 0) headline else next,
                    maxLines = if (expanded) Int.MAX_VALUE else LINE_ROOM,
                    onCut = { if (!expanded) cut = if (it) cut + i else cut - i },
                    onClick = { open(line) },
                )
            }
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .testTag("brief")
            .padding(horizontal = DesignTokens.Spacing.screen)
            .padding(top = if (compact) 0.dp else DesignTokens.Spacing.xs),
    ) {
        // Unseen: holds the height of the answer, so nothing under the headline moves when one arrives.
        Column(Modifier.alpha(0f).clearAndSetSemantics {}) {
            SentenceRow("", headline, minLines = if (compact) 1 else LINE_ROOM)
            if (!compact) SentenceRow("", next, minLines = LINE_ROOM)
            Text("", style = small, minLines = captionLines)
        }
        Column(Modifier.fillMaxWidth()) {
            if (compact) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.l)) { sentences() }
            } else {
                sentences()
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    caption(brief, compact),
                    Modifier.weight(1f),
                    style = small,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = captionLines,
                    overflow = TextOverflow.Ellipsis,
                )
                if (more || expanded) {
                    // No taller than the caption; Compose still gives it a 48dp touch target.
                    Text(
                        stringResource(if (expanded) R.string.brief_less else R.string.brief_all),
                        Modifier.clickable(role = Role.Button) { expanded = !expanded }.padding(start = DesignTokens.Spacing.s),
                        style = small,
                        color = act,
                        maxLines = 1,
                    )
                }
            }
        }
    }
    picked?.let { line ->
        LineStories(line.storyKeys.mapNotNull(stories::get), onDismiss = { picked = null }) {
            picked = null
            onOpenStory(it)
        }
    }
}

/** One sentence of the headline, at least 48dp tall. With [onClick] it is a button, and a chevron says so. */
@Composable
private fun SentenceRow(
    text: String,
    style: TextStyle,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onCut: (Boolean) -> Unit = {},
    onClick: (() -> Unit)? = null,
) {
    val open = stringResource(R.string.brief_open)
    Row(
        Modifier
            .clip(MaterialTheme.shapes.small)
            .then(if (onClick == null) Modifier else Modifier.clickable(onClickLabel = open, role = Role.Button, onClick = onClick))
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            Modifier.weight(1f, fill = false),
            style = style,
            minLines = minLines,
            maxLines = maxOf(maxLines, minLines),
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { onCut(it.hasVisualOverflow) },
        )
        if (onClick != null) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}

/** The sentences shown before the reader asks for the rest, and the text lines each may take. */
private const val SHOWN_LINES = 2
private const val LINE_ROOM = 2

/** The sentence of every state but a written brief. */
@Composable
private fun plainSentence(brief: BriefUi): String =
    when (brief) {
        BriefUi.Hidden, BriefUi.Loading -> stringResource(R.string.brief_loading)
        BriefUi.FirstVisit -> stringResource(R.string.brief_first)
        is BriefUi.NothingNew ->
            brief.since?.let { stringResource(R.string.brief_nothing, moment(it)) } ?: stringResource(R.string.brief_nothing_week)
        BriefUi.NotReached -> stringResource(R.string.brief_unreached)
        BriefUi.SignedOut -> stringResource(R.string.brief_signed_out)
        is BriefUi.Ready -> pluralStringResource(R.plurals.brief_unchecked, brief.fresh, brief.fresh)
    }

/** Since when, who wrote it, and how much was left out. */
@Composable
private fun caption(
    brief: BriefUi,
    compact: Boolean,
): String =
    when (brief) {
        BriefUi.Hidden, BriefUi.Loading -> ""
        BriefUi.FirstVisit -> stringResource(R.string.brief_first_body)
        is BriefUi.NothingNew -> stringResource(R.string.brief_nothing_body)
        BriefUi.NotReached -> stringResource(R.string.brief_unreached_body)
        BriefUi.SignedOut -> stringResource(R.string.brief_signed_out_body)
        is BriefUi.Ready -> {
            val since = brief.since?.let { stringResource(R.string.brief_since, moment(it)) } ?: stringResource(R.string.brief_week)
            val who = stringResource(if (brief.source == AskSource.Model) R.string.brief_by_model else R.string.brief_by_rules)
            val removed =
                if (brief.removed == 0) null else pluralStringResource(R.plurals.brief_removed, brief.removed, brief.removed)
            // On one line the end may be cut, so there who wrote it comes first.
            (if (compact) listOfNotNull(who, removed, since) else listOfNotNull(since, who, removed)).joinToString(" \u00b7 ")
        }
    }

/** A day and a time of day, as the phone writes them. */
@Composable
private fun moment(at: Instant): String {
    val locale = LocalConfiguration.current.locales[0]
    val pattern = DateFormat.getBestDateTimePattern(locale, "EEEjm")
    return DateTimeFormatter.ofPattern(pattern, locale).format(at.atZone(ZoneId.systemDefault()))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LineStories(
    stories: List<Story>,
    onDismiss: () -> Unit,
    onOpen: (Story) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding()) {
            items(stories, key = { it.activityKey }) { story ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { onOpen(story) }
                        .semantics(mergeDescendants = true) {}
                        .heightIn(min = 56.dp)
                        .padding(horizontal = DesignTokens.Spacing.screen, vertical = DesignTokens.Spacing.s),
                ) {
                    Text(story.title, style = MaterialTheme.typography.bodyLarge)
                    TlpBadge(story.tlp)
                }
            }
        }
    }
}
