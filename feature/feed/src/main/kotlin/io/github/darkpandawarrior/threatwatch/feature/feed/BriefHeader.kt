package io.github.darkpandawarrior.threatwatch.feature.feed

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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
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
    lines: Int = 3,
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

    val link = TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline))
    val sentence =
        buildAnnotatedString {
            if (brief is BriefUi.Ready && brief.lines.isNotEmpty()) {
                brief.lines.forEachIndexed { i, line ->
                    if (i > 0) append(" ")
                    withLink(LinkAnnotation.Clickable("line$i", link) { open(line) }) { append(line.text) }
                }
            } else {
                append(plainSentence(brief))
            }
        }
    Column(
        modifier
            .fillMaxWidth()
            .testTag("brief")
            .padding(horizontal = DesignTokens.Spacing.screen)
            .padding(top = DesignTokens.Spacing.s),
    ) {
        Text(
            sentence,
            style = MaterialTheme.typography.headlineMedium,
            minLines = lines,
            maxLines = if (expanded) Int.MAX_VALUE else lines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
        )
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                caption(brief),
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (overflows || expanded) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(stringResource(if (expanded) R.string.brief_less else R.string.brief_all))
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
private fun caption(brief: BriefUi): String =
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
            listOfNotNull(since, who, removed).joinToString(" \u00b7 ")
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
