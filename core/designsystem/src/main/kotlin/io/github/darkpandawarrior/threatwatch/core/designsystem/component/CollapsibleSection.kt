package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.R
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.motionEffectsSpring
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.motionSpatialSpring

/**
 * The header of a collapsible section: the whole row toggles, it reads as a heading with an expanded or
 * collapsed state, and [summary] stands in for the content while it is hidden.
 *
 * Use it on its own as a `LazyColumn` item when the section's rows are lazy items too; otherwise use
 * [CollapsibleSection]. It applies the screen gutter itself.
 */
@Composable
fun CollapsibleHeader(
    title: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null,
    summary: String? = null,
    summaryModifier: Modifier = Modifier,
) {
    val state = stringResource(if (expanded) R.string.ds_expanded else R.string.ds_collapsed)
    val turn by animateFloatAsState(if (expanded) 180f else 0f, motionSpatialSpring(), label = "sectionChevron")
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(
                    onClickLabel = stringResource(if (expanded) R.string.ds_collapse else R.string.ds_expand),
                    role = Role.Button,
                ) { onExpandedChange(!expanded) }
                .semantics {
                    heading()
                    stateDescription = state
                }.heightIn(min = 48.dp)
                .padding(horizontal = DesignTokens.Spacing.screen, vertical = DesignTokens.Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m),
    ) {
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
                Text(title, Modifier.weight(1f, fill = false).alignByBaseline(), style = MaterialTheme.typography.titleMedium)
                if (count != null) {
                    Text(
                        count.toString(),
                        Modifier.alignByBaseline(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (!expanded && summary != null) {
                Text(summary, summaryModifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Icon(
            Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            modifier = Modifier.rotate(turn),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * A [CollapsibleHeader] over [content], which grows and shrinks with it (at once under reduced motion). The
 * caller owns [expanded]; keep it saveable. Collapsed content leaves composition, so hoist any state it has.
 */
@Composable
fun CollapsibleSection(
    title: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null,
    summary: String? = null,
    summaryModifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier) {
        CollapsibleHeader(title, expanded, onExpandedChange, count = count, summary = summary, summaryModifier = summaryModifier)
        // The springs snap under reduced motion, so there is no separate still branch.
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(motionSpatialSpring()) + fadeIn(motionEffectsSpring()),
            exit = shrinkVertically(motionSpatialSpring()) + fadeOut(motionEffectsSpring()),
        ) {
            Column(content = content)
        }
    }
}
