package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.withStyle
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
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.TlpBadge
import io.github.darkpandawarrior.threatwatch.core.domain.ask.AskSource
import io.github.darkpandawarrior.threatwatch.core.domain.ask.BriefLine
import io.github.darkpandawarrior.threatwatch.core.model.Story
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The sentence Now opens with. It takes [lines] lines from the start and keeps them in every state, so nothing
 * under it moves when the answer arrives; a longer answer opens only when the reader asks. Each sentence of the
 * brief is a link to the stories it came from.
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
    var overflows by remember(brief) { mutableStateOf(false) }
    var picked by remember(brief) { mutableStateOf<BriefLine?>(null) }
    val stories = (brief as? BriefUi.Ready)?.stories.orEmpty()

    fun open(line: BriefLine) {
        val named = line.storyKeys.mapNotNull(stories::get)
        if (named.size == 1) onOpenStory(named.first()) else picked = line
    }

    val act = MaterialTheme.colorScheme.primary
    val sentence =
        buildAnnotatedString {
            if (brief is BriefUi.Ready && brief.lines.isNotEmpty()) {
                brief.lines.forEachIndexed { i, line ->
                    if (i > 0) append(" ")
                    // A link in the action colour, with a mark at its end: each says it opens something.
                    withLink(LinkAnnotation.Clickable("line$i") { open(line) }) {
                        append(line.text)
                        withStyle(SpanStyle(color = act)) { append("\u00a0\u203a") }
                    }
                }
            } else {
                append(plainSentence(brief))
            }
        }
    // A short window gives the sentence one line and the caption one, so a whole story still fits under them.
    val lines = if (compact) 1 else 2
    val captionLines = if (compact) 1 else 2
    val large = if (compact) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium
    val small = MaterialTheme.typography.labelMedium
    Box(
        modifier
            .fillMaxWidth()
            .testTag("brief")
            .padding(horizontal = DesignTokens.Spacing.screen)
            .padding(top = if (compact) 0.dp else DesignTokens.Spacing.xs),
    ) {
        // Unseen: holds the height of the longest answer, so nothing under the sentence moves when one arrives.
        Column(Modifier.alpha(0f).clearAndSetSemantics {}) {
            Text("", style = large, minLines = lines)
            Text("", style = small, minLines = captionLines)
        }
        Column(Modifier.fillMaxWidth()) {
            Text(
                sentence,
                style = large,
                maxLines = if (expanded) Int.MAX_VALUE else lines,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    caption(brief, compact),
                    Modifier.weight(1f),
                    style = small,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = captionLines,
                    overflow = TextOverflow.Ellipsis,
                )
                if (overflows || expanded) {
                    // No taller than the caption; Compose still gives it a 48dp touch target.
                    Text(
                        stringResource(if (expanded) R.string.brief_less else R.string.brief_all),
                        Modifier.clickable(role = Role.Button) { expanded = !expanded }.padding(start = DesignTokens.Spacing.s),
                        style = MaterialTheme.typography.labelLarge,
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

/** The sentence of every state but a written brief. */
@Composable
private fun plainSentence(brief: BriefUi): String =
    when (brief) {
        BriefUi.Hidden, BriefUi.Loading -> stringResource(R.string.brief_loading)
        BriefUi.FirstVisit -> stringResource(R.string.brief_first)
        is BriefUi.NothingNew -> stringResource(R.string.brief_nothing, moment(brief.since))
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
            val since = stringResource(R.string.brief_since, moment(brief.since))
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
