package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.MorphingFab
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Watch
import io.github.darkpandawarrior.threatwatch.core.domain.insight.toWatch
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters

/** What to call each section key. Empty until the sections have loaded. */
internal fun SectionsState.labels(): Map<String, String> =
    (this as? SectionsState.Loaded)?.sections?.associate { it.key to it.label }.orEmpty()

/** What watching this list would save, or null when neither a section nor a filter narrows it. A search alone does not. */
internal fun watchOf(
    section: String?,
    text: String,
    filters: FeedFilters,
    labels: Map<String, String>,
): Watch? =
    if (section == null && filters.isEmpty) null else FeedQuery(sectionKey = section, text = text, filters = filters).toWatch(labels)

/** Says why a list narrowed by a CVE and nothing else a subscription can hold has no Watch button. */
@Composable
internal fun CannotWatchLine(
    watch: Watch?,
    filters: FeedFilters,
) {
    if (watch == null || watch.seed != null || filters.cves.isEmpty()) return
    Text(
        stringResource(R.string.feed_watch_no_cve),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = DesignTokens.Spacing.screen, vertical = DesignTokens.Spacing.xs),
    )
}

/** The room the Watch button takes, so the last story can be scrolled clear of it. */
internal val WATCH_CLEARANCE = 72.dp

/**
 * The floating buttons over a story list: scroll to top, and under it Watch when the list can be watched. Watch
 * carries its word at the top of the list and only its icon once the list has been scrolled. The list's position
 * is read here so that scrolling recomposes the buttons and nothing above them.
 */
@Composable
internal fun FeedFabs(
    listState: LazyListState,
    watch: Watch?,
    onWatch: (Watch) -> Unit,
    onTop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val showTop by remember(listState) { derivedStateOf { listState.firstVisibleItemIndex > SHOW_TOP_AFTER } }
    val expanded by remember(listState) { derivedStateOf { !listState.canScrollBackward } }
    Column(
        modifier.padding(DesignTokens.Spacing.l),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m),
    ) {
        MorphingFab(
            visible = showTop,
            onClick = onTop,
            icon = Icons.Filled.KeyboardArrowUp,
            contentDescription = stringResource(io.github.darkpandawarrior.threatwatch.core.designsystem.R.string.ds_scroll_top),
        )
        if (watch?.seed != null) {
            val label = stringResource(R.string.feed_watch)
            // The library animates a change of [expanded] by the system's motion setting only. Under the app's own,
            // a new button for each state draws it at once.
            key(if (LocalReducedMotion.current) expanded else Unit) {
                ExtendedFloatingActionButton(
                    text = { Text(label) },
                    // The button hides its own word from screen readers, and drops it when collapsed, so the icon names it.
                    icon = { Icon(Icons.Filled.Notifications, contentDescription = label) },
                    onClick = { onWatch(watch) },
                    expanded = expanded,
                )
            }
        }
    }
}

private const val SHOW_TOP_AFTER = 4
