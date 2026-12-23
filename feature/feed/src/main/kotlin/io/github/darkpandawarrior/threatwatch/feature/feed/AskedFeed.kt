package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.ask.AskSource

/**
 * A question from the Ask bar for the Now screen: the query to show and, when an engine read it from words, who
 * did and what it left out. A plain text search has no [source].
 */
@Immutable
data class AskedFeed(
    val query: FeedQuery,
    val source: AskSource? = null,
    val dropped: List<String> = emptyList(),
)

/** Who read the words, and what they did not understand. */
@Immutable
data class AskNote(
    val source: AskSource,
    val dropped: List<String>,
)

/** The words being searched for, as a chip that clears them, and the note on who read the last question. */
@Composable
internal fun AskedLine(
    text: String,
    note: AskNote?,
    onClearText: () -> Unit,
    onDismissNote: () -> Unit,
) {
    if (text.isBlank() && note == null) return
    Column(Modifier.fillMaxWidth().padding(start = DesignTokens.Spacing.screen, end = DesignTokens.Spacing.xs)) {
        if (text.isNotBlank()) {
            val clear = stringResource(R.string.feed_search_clear)
            InputChip(
                selected = true,
                onClick = onClearText,
                label = { Text(stringResource(R.string.feed_asked_text, text)) },
                trailingIcon = { Icon(Icons.Filled.Close, contentDescription = clear) },
            )
        }
        if (note != null) {
            val who =
                stringResource(if (note.source == AskSource.Model) R.string.feed_asked_model else R.string.feed_asked_rules)
            val left = if (note.dropped.isEmpty()) "" else " " + stringResource(R.string.feed_asked_dropped, note.dropped.joinToString())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    who + left,
                    Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                IconButton(onClick = onDismissNote) { Icon(Icons.Filled.Close, stringResource(R.string.feed_asked_dismiss)) }
            }
        }
    }
}
