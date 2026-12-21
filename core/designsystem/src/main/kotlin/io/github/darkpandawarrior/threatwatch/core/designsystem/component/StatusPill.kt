package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight

/**
 * The one status pill: a dot in the pure [tone] and a label on a 14% tint of it. The label is
 * darkened toward `onSurface` ([asLabelOn]) so it clears 4.5:1 in light and dark. Status is always
 * dot plus word, never colour alone.
 */
@Composable
fun StatusPill(
    label: String,
    tone: StatusTone,
    modifier: Modifier = Modifier,
) = StatusPill(label, tone.color, modifier)

/** The same pill in any [color] (the ransomware marker uses its own theme colour). */
@Composable
fun StatusPill(
    label: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.14f),
        shape = CircleShape,
    ) {
        Row(
            modifier =
                Modifier.padding(
                    horizontal = DesignTokens.Spacing.m,
                    vertical = DesignTokens.Spacing.xs,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(DesignTokens.Spacing.s)
                        .clip(CircleShape)
                        .background(color),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = color.asLabelOn(MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.padding(start = DesignTokens.Spacing.s),
            )
        }
    }
}
