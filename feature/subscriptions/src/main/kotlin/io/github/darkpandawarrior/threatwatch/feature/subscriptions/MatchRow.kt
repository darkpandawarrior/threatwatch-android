package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionChip
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.SharedScopes
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.pressScale
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.storySectionKey
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.storySharedBounds
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.storyTitleKey
import io.github.darkpandawarrior.threatwatch.core.domain.RelativeTime
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import java.time.Instant

/**
 * A matched story, denser than the feed card (title on two lines, one metadata line, no teaser) so a screen shows
 * several. Same shared-bounds keys as the feed card: the title and section chip fly into the story screen.
 */
@Composable
fun MatchRow(
    story: StoryCard,
    now: Instant,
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
        Column(Modifier.padding(DesignTokens.Spacing.m), verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
            Text(
                story.title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.storySharedBounds(storyTitleKey(story.activityKey), scopes),
            )
            // A flow, so a section name is never cut: the age moves to the next line instead.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                SectionChip(story.sectionLabel, Modifier.storySharedBounds(storySectionKey(story.activityKey), scopes))
                Text(
                    RelativeTime.ago(now, story.publishedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
