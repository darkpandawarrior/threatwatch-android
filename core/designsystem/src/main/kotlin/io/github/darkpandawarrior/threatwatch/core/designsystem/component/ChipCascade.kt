package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.staggeredEnter

/**
 * A labelled group of tags (actors, CVEs, techniques...) that wraps onto as many lines as it needs and
 * whose chips rise in one after another. Renders nothing for an empty list, so a story without CVEs has
 * no empty heading.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipCascade(
    label: String,
    items: List<String>,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
        SectionLabel(label)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
        ) {
            items.forEachIndexed { index, item -> TagChip(item, Modifier.staggeredEnter(index)) }
        }
    }
}
