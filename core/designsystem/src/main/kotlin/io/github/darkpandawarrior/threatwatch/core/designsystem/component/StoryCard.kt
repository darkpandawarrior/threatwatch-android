package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens

/**
 * The small tonal label naming a story's section; shared between the list and the story. Neutral: it is not an action.
 * A long name takes a second line; it is never cut.
 */
@Composable
fun SectionChip(
    label: String,
    modifier: Modifier = Modifier,
) {
    Surface(modifier, shape = DesignTokens.Shape.chip, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = DesignTokens.Spacing.m, vertical = DesignTokens.Spacing.xs),
        )
    }
}

/** Skeleton shaped like a story in a list, for the loading state. Decorative; the container carries the description. */
@Composable
fun StoryCardSkeleton(modifier: Modifier = Modifier) {
    Surface(
        modifier.fillMaxWidth().clearAndSetSemantics { },
        shape = DesignTokens.Shape.card,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(DesignTokens.Spacing.l), verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m)) {
            SkeletonBlock(Modifier.fillMaxWidth(0.3f).height(20.dp))
            SkeletonBlock(Modifier.fillMaxWidth().height(22.dp))
            SkeletonBlock(Modifier.fillMaxWidth(0.8f).height(22.dp))
            SkeletonBlock(Modifier.fillMaxWidth().height(14.dp))
            SkeletonBlock(Modifier.fillMaxWidth(0.55f).height(14.dp))
        }
    }
}
