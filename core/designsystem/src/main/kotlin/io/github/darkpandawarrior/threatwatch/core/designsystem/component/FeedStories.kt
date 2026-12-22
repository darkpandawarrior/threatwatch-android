package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.R
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.SharedScopes
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.pressScale
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.storySectionKey
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.storySharedBounds
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.storyTitleKey
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.LocalCompactCards
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.sectionColorOrNeutral

/** The newest story: one large tonal surface with its headline, teaser and read time. */
@Composable
fun LeadStory(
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
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().pressScale(interaction),
        shape = RoundedCornerShape(LEAD_CORNER),
        color = MaterialTheme.colorScheme.surfaceContainer,
        interactionSource = interaction,
    ) {
        Column(Modifier.padding(DesignTokens.Spacing.l), verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
            val read = if (readTimeMinutes > 0) stringResource(R.string.ds_story_read_time, readTimeMinutes) else null
            StoryMeta(activityKey, sectionLabel.takeIf { showSection }, listOfNotNull(publishedLabel, read), scopes)
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.storySharedBounds(storyTitleKey(activityKey), scopes),
            )
            if (atAGlance.isNotBlank() && !LocalCompactCards.current) {
                Text(atAGlance, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Every other story: section, age and headline, with a thin line under it. */
@Composable
fun StoryRow(
    activityKey: String,
    title: String,
    sectionLabel: String,
    publishedLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    scopes: SharedScopes? = null,
    showSection: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(interaction, ripple(), role = Role.Button, onClick = onClick)
                .padding(horizontal = DesignTokens.Spacing.screen, vertical = DesignTokens.Spacing.m),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
        ) {
            StoryMeta(activityKey, sectionLabel.takeIf { showSection }, listOf(publishedLabel), scopes)
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.storySharedBounds(storyTitleKey(activityKey), scopes),
            )
        }
        HorizontalDivider(Modifier.padding(horizontal = DesignTokens.Spacing.screen), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** The section's name in its colour and what follows it; a long name takes a line of its own and is never cut. */
@Composable
private fun StoryMeta(
    activityKey: String,
    sectionLabel: String?,
    rest: List<String>,
    scopes: SharedScopes?,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
        if (sectionLabel != null) {
            Text(
                sectionLabel,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = sectionColorOrNeutral(sectionLabel),
                modifier = Modifier.storySharedBounds(storySectionKey(activityKey), scopes),
            )
        }
        rest.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

private val LEAD_CORNER = 24.dp
