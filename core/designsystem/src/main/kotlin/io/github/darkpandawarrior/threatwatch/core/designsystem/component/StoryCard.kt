package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.R
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.SharedScopes
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.pressScale
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.storySectionKey
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.storySharedBounds
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.storyTitleKey

/**
 * One story in a list: section chip and age on top, serif headline, the "at a glance" teaser, read time.
 * Takes plain values (not the model class) so every feature can use it. The headline and the section chip
 * are shared-element ends (see [storySharedBounds]) that the detail screen picks up. Springs on press.
 */
@Composable
fun StoryCard(
    activityKey: String,
    title: String,
    atAGlance: String,
    sectionLabel: String,
    publishedLabel: String,
    readTimeMinutes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    scopes: SharedScopes? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().pressScale(interaction),
        shape = DesignTokens.Shape.card,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        interactionSource = interaction,
    ) {
        Column(Modifier.padding(DesignTokens.Spacing.l), verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SectionChip(sectionLabel, Modifier.weight(1f, fill = false).storySharedBounds(storySectionKey(activityKey), scopes))
                Spacer(Modifier.padding(horizontal = DesignTokens.Spacing.xs))
                Text(
                    publishedLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.storySharedBounds(storyTitleKey(activityKey), scopes),
            )
            if (atAGlance.isNotBlank()) {
                Text(
                    atAGlance,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (readTimeMinutes > 0) {
                Text(
                    stringResource(R.string.ds_story_read_time, readTimeMinutes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** The small tonal label naming a story's section; shared between card and detail. */
@Composable
fun SectionChip(
    label: String,
    modifier: Modifier = Modifier,
) {
    Surface(modifier, shape = DesignTokens.Shape.chip, color = MaterialTheme.colorScheme.primaryContainer) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = DesignTokens.Spacing.m, vertical = DesignTokens.Spacing.xs),
        )
    }
}

/** Skeleton shaped like a [StoryCard], for the loading state. Decorative; the container carries the description. */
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
