package io.github.darkpandawarrior.threatwatch.feature.insights

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpIconButton
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpItem
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.OfferAskCommands
import io.github.darkpandawarrior.threatwatch.feature.insights.map.ThreatMapScreen
import java.time.ZoneId

/** The two views of the Radar tab. */
internal enum class RadarView(
    val label: Int,
) {
    Map(R.string.map_view_map),
    Radar(R.string.map_view_radar),
}

/** From this width the switch between the two views fits in the top bar. */
private val SWITCH_IN_BAR_FROM = 600.dp

/**
 * The Map tab: the threat map first, the radar one tap away. It adds its own rows to the Ask sheet. Which view is
 * open, and the country picked on the map, outlive rotation and leaving the tab.
 */
@Composable
internal fun RadarHome(
    state: RadarState,
    zone: ZoneId,
    actions: RadarActions,
    modifier: Modifier = Modifier,
) {
    var view by rememberSaveable { mutableStateOf(RadarView.Map) }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }

    OfferAskCommands(
        radarCommands(
            state,
            actions,
            TabMoves(
                pickCountry = {
                    picked = it
                    view = RadarView.Map
                },
                show = { view = it },
            ),
        ),
    )

    BoxWithConstraints(modifier) {
        val wide = maxWidth >= SWITCH_IN_BAR_FROM
        val switch = @Composable { m: Modifier -> ViewSwitch(view, { view = it }, m) }
        val inBar: @Composable () -> Unit = { switch(Modifier) }
        val below: @Composable () -> Unit = {
            if (!wide) switch(Modifier.fillMaxWidth().padding(horizontal = DesignTokens.Spacing.screen))
        }
        when (view) {
            RadarView.Map -> {
                val mapActions: @Composable RowScope.() -> Unit = {
                    IconButton(onClick = actions.onRefresh) { Icon(Icons.Filled.Refresh, stringResource(R.string.radar_refresh)) }
                    MapHelpButton()
                }
                if (wide) {
                    ThreatMapScreen(state, zone, actions, picked, { picked = it }, title = inBar, topActions = mapActions)
                } else {
                    ThreatMapScreen(state, zone, actions, picked, { picked = it }, topActions = mapActions, belowTitle = below)
                }
            }
            RadarView.Radar ->
                if (wide) {
                    RadarScreen(state, zone, actions, title = inBar)
                } else {
                    RadarScreen(state, zone, actions, belowTitle = below)
                }
        }
    }
}

@Composable
private fun MapHelpButton() {
    HelpIconButton(
        title = stringResource(R.string.map_title),
        items =
            listOf(
                HelpItem(stringResource(R.string.map_help_light_heading), stringResource(R.string.map_help_light_body)),
                HelpItem(stringResource(R.string.map_help_replay_heading), stringResource(R.string.map_help_replay_body)),
                HelpItem(stringResource(R.string.map_help_target_heading), stringResource(R.string.map_help_target_body)),
            ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ViewSwitch(
    selected: RadarView,
    onSelect: (RadarView) -> Unit,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(modifier) {
        RadarView.entries.forEachIndexed { i, view ->
            SegmentedButton(
                selected = view == selected,
                onClick = { onSelect(view) },
                shape = SegmentedButtonDefaults.itemShape(i, RadarView.entries.size),
            ) { Text(stringResource(view.label)) }
        }
    }
}
