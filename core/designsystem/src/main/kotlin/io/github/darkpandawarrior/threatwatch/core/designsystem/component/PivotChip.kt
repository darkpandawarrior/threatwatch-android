package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.R

/**
 * A name the reader can follow: tapping it lists the stories about it. [monospace] is for identifiers, where one
 * character matters (vulnerability and technique ids). A long name takes a second line. [labelModifier] is applied
 * to the name itself, which semantics set on the chip do not cover.
 */
@Composable
fun PivotChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    monospace: Boolean = false,
    labelModifier: Modifier = Modifier,
) {
    val action = stringResource(R.string.ds_pivot_action, text)
    val style = MaterialTheme.typography.labelMedium
    AssistChip(
        onClick = onClick,
        label = {
            Text(
                text,
                // The theme's small label is monospaced, so a name has to ask for the reading face.
                style = style.copy(fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = labelModifier.padding(vertical = DesignTokens.Spacing.xs),
            )
        },
        // Only the spoken action is set here; the chip's own click stays.
        modifier = modifier.semantics { onClick(label = action, action = null) },
        colors = AssistChipDefaults.assistChipColors(containerColor = Color.Transparent, labelColor = MaterialTheme.colorScheme.onSurface),
        border = AssistChipDefaults.assistChipBorder(enabled = true, borderColor = MaterialTheme.colorScheme.outlineVariant),
    )
}
