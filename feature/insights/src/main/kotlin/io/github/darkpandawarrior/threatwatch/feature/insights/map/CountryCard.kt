package io.github.darkpandawarrior.threatwatch.feature.insights.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.domain.insight.ValueCount
import io.github.darkpandawarrior.threatwatch.core.domain.map.CountryHeat
import io.github.darkpandawarrior.threatwatch.feature.insights.R

/**
 * One country, over the bottom of the screen so the map above it stays in view. [span] is the window in words, and
 * [newest] is how many of its stories were counted, when it holds more.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CountryCard(
    country: CountryHeat,
    span: String,
    newest: Int?,
    onSee: () -> Unit,
    onWatch: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = categoryColors(listOf(country.category)).getValue(country.category)
    val opened = stringResource(R.string.map_card_pane, country.name)
    Surface(
        modifier.fillMaxWidth().testTag("country-card").semantics { paneTitle = opened },
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
    ) {
        Column(
            // Large text on a short screen: the card scrolls inside itself.
            Modifier.verticalScroll(rememberScrollState()).padding(DesignTokens.Spacing.l),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
                Dot(color)
                Text(country.name, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, stringResource(R.string.map_card_close)) }
            }
            val counted =
                if (newest == null) {
                    pluralStringResource(R.plurals.map_card_count, country.count, country.count, span)
                } else {
                    pluralStringResource(R.plurals.map_card_count_partial, country.count, country.count, newest, span)
                }
            Text(counted, style = MaterialTheme.typography.bodyLarge)
            // The actions come before the detail, so large text never pushes them out of sight.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m)) {
                Button(onClick = onSee) { Text(stringResource(R.string.map_card_see)) }
                OutlinedButton(onClick = onWatch) { Text(stringResource(R.string.radar_watch)) }
            }
            Note(stringResource(R.string.map_card_category, country.category))
            Names(R.string.map_card_actors, country.actors)
            Names(R.string.map_card_malware, country.malware)
            if (country.place == null) Note(stringResource(R.string.map_no_position))
        }
    }
}

@Composable
private fun Names(
    label: Int,
    names: List<ValueCount>,
) {
    if (names.isEmpty()) return
    Text(stringResource(label, names.joinToString { "${it.name} (${it.stories})" }), style = MaterialTheme.typography.bodyMedium)
}
