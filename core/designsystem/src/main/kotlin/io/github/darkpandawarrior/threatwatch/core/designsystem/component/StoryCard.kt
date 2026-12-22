package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.unit.sp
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
import androidx.compose.ui.platform.LocalDensity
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
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.LocalCompactCards

/**
 * One story in a list: ONE metadata row (section chip, age, read time), the serif headline, and a two-line "at a
 * glance" teaser. Takes plain values (not the model class) so every feature can use it. The headline and the section
 * chip are shared-element ends (see [storySharedBounds]) that the detail screen picks up. Springs on press.
 *
 * [showSection] is false where the list around the card already names its section.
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
    showSection: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val compact = LocalCompactCards.current
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().pressScale(interaction),
        shape = DesignTokens.Shape.card,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        interactionSource = interaction,
    ) {
        Column(
            Modifier.padding(horizontal = DesignTokens.Spacing.l, vertical = if (compact) DesignTokens.Spacing.s else DesignTokens.Spacing.m),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
        ) {
            // One line normally, with the section name giving way (ellipsis). At large font sizes a flow: the age and
            // read time drop to a second line instead of squeezing the section name down to "...".
            val chip = Modifier.storySharedBounds(storySectionKey(activityKey), scopes)
            if (LocalDensity.current.fontScale > WRAP_FONT_SCALE) {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showSection) SectionChip(sectionLabel, chip)
                    CardMeta(publishedLabel, readTimeMinutes)
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
                    if (showSection) SectionChip(sectionLabel, Modifier.weight(1f, fill = false).then(chip))
                    CardMeta(publishedLabel, readTimeMinutes)
                }
            }
            Text(
                title,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = CARD_TITLE_SIZE, lineHeight = CARD_TITLE_LINE),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (compact) 2 else 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.storySharedBounds(storyTitleKey(activityKey), scopes),
            )
            if (atAGlance.isNotBlank() && !compact) {
                Text(
                    atAGlance,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private val CARD_TITLE_SIZE = 18.sp
private val CARD_TITLE_LINE = 24.sp

/** The small tonal label naming a story's section; shared between card and detail. Neutral: it is not an action. */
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

private const val WRAP_FONT_SCALE = 1.3f

/** The age and the read time: the tail of a card's metadata line. */
@Composable
private fun CardMeta(
    publishedLabel: String,
    readTimeMinutes: Int,
) {
    Text(
        publishedLabel,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
    )
    if (readTimeMinutes > 0) {
        Text(
            stringResource(R.string.ds_story_read_time, readTimeMinutes),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
