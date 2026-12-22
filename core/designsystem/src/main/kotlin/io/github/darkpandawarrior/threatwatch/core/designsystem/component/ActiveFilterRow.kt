package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.R
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.motionEffectsSpring
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.motionSpatialSpring

/** One filter that is on: [id] is unique in the row and is what the caller removes by. */
data class ActiveFilter(val id: String, val label: String)

/** The filters that are on, each removable with a tap. Takes no space when there are none. */
@Composable
fun ActiveFilterRow(
    filters: List<ActiveFilter>,
    onRemove: (ActiveFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (filters.isEmpty()) return
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = DesignTokens.Spacing.screen),
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
    ) {
        items(filters, key = { it.id }) { filter ->
            val remove = stringResource(R.string.ds_remove_filter, filter.label)
            AssistChip(
                onClick = { onRemove(filter) },
                label = { Text(filter.label) },
                trailingIcon = {
                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(DesignTokens.Size.iconInline))
                },
                modifier =
                    Modifier
                        .animateItem(motionEffectsSpring(), motionSpatialSpring(), motionEffectsSpring())
                        .semantics { contentDescription = remove },
            )
        }
    }
}
