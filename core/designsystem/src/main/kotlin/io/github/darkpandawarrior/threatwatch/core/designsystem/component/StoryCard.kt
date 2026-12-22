package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.LocalBoil
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.RoughPen
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.roughLine
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.LocalSemanticColors
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThreatColors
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

/**
 * One story in a list: a left accent bar in the section's colour, then ONE metadata row (section chip, age, read
 * time, ransomware mark), the serif headline, and a two-line "at a glance" teaser. Takes plain values (not the
 * model class) so every feature can use it. The headline and the section chip are shared-element ends (see
 * [storySharedBounds]) that the detail screen picks up. Springs on press.
 *
 * The accent is never the only carrier of meaning: the section name is always written out in the chip.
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
    ransomware: Boolean = false,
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
        Row(Modifier.height(IntrinsicSize.Min)) {
            AccentBar(sectionAccent(sectionLabel), Modifier.width(ACCENT_BAR_WIDTH).fillMaxHeight())
            Column(
                Modifier.padding(horizontal = DesignTokens.Spacing.l, vertical = DesignTokens.Spacing.m),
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
                        SectionChip(sectionLabel, chip)
                        CardMeta(ransomware, publishedLabel, readTimeMinutes)
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
                        SectionChip(sectionLabel, Modifier.weight(1f, fill = false).then(chip))
                        CardMeta(ransomware, publishedLabel, readTimeMinutes)
                    }
                }
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = CARD_TITLE_SIZE, lineHeight = CARD_TITLE_LINE),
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
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private val ACCENT_BAR_WIDTH = 8.dp
private val ACCENT_STROKE = 3.4.dp
private val ACCENT_INSET = 10.dp

/**
 * The section's colour as a pencil stroke down the card's left edge. It boils gently (one shared tick from
 * `ProvideBoil`, so a whole list costs one timer) and is still under reduced motion or when nothing provides a boil.
 */
@Composable
private fun AccentBar(
    color: Color,
    modifier: Modifier,
) {
    val boil = LocalBoil.current
    val pen = remember { RoughPen() }
    Canvas(modifier.clearAndSetSemantics { }) {
        val inset = ACCENT_INSET.toPx()
        if (size.height <= 2f * inset) return@Canvas
        pen.color = color
        pen.roughness = ACCENT_ROUGHNESS
        pen.strokeWidth = ACCENT_STROKE.toPx()
        pen.variant = boil?.value ?: 0
        roughLine(pen, Offset(size.width / 2f, inset), Offset(size.width / 2f, size.height - inset), color, pen.strokeWidth)
    }
}

private const val ACCENT_ROUGHNESS = 0.45f
private val CARD_TITLE_SIZE = 18.sp
private val CARD_TITLE_LINE = 24.sp

/** A stable colour per section name, from the theme and the semantic palette, so a section keeps its colour everywhere. */
@Composable
fun sectionAccent(sectionLabel: String): Color {
    val cs = MaterialTheme.colorScheme
    val sem = LocalSemanticColors.current
    val palette = listOf(cs.primary, sem.info, sem.success, sem.warning, cs.tertiary, sem.ransomware)
    return palette[sectionAccentIndex(sectionLabel, palette.size)]
}

/** Which palette slot a section uses: a stable hash of its lowercased name (not String.hashCode of a locale-cased one). */
internal fun sectionAccentIndex(
    sectionLabel: String,
    size: Int,
): Int = (sectionLabel.trim().lowercase(java.util.Locale.ROOT).hashCode() and Int.MAX_VALUE) % size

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

private const val WRAP_FONT_SCALE = 1.3f

/** The ransomware mark, the age and the read time: the tail of a card's metadata line. */
@Composable
private fun CardMeta(
    ransomware: Boolean,
    publishedLabel: String,
    readTimeMinutes: Int,
) {
    if (ransomware) {
        Icon(
            Icons.Filled.Warning,
            contentDescription = stringResource(R.string.ds_ransomware),
            tint = ThreatColors.ransomware,
            modifier = Modifier.size(DesignTokens.Size.iconInline),
        )
    }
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
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
    }
}
