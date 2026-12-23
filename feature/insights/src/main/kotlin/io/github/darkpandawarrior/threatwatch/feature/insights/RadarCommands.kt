package io.github.darkpandawarrior.threatwatch.feature.insights

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.darkpandawarrior.threatwatch.core.domain.map.countryHeat
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.AskCommand

/** What a command does to the Map tab itself. */
internal class TabMoves(
    val pickCountry: (String) -> Unit,
    val show: (RadarView) -> Unit,
)

/**
 * What the Map tab adds to the Ask sheet, in the order it is listed before anything is typed. Countries come
 * from the stories of the window on screen. Names, watches and screens are the app's, on every main screen.
 */
@Composable
internal fun radarCommands(
    state: RadarState,
    actions: RadarActions,
    moves: TabMoves,
): List<AskCommand> {
    val sample = (state.current as? Half.Loaded)?.sample
    val countries = remember(sample) { countryHeat(sample?.stories.orEmpty()) }
    val commands = mutableListOf<AskCommand>()

    val country = stringResource(R.string.radar_kind_country)
    countries.forEach { held ->
        val counted = pluralStringResource(R.plurals.radar_total, held.count, held.count)
        commands += AskCommand(held.name, "$country, $counted") { moves.pickCountry(held.name) }
    }

    val go = stringResource(R.string.command_go)
    commands += AskCommand(stringResource(R.string.map_title), go) { moves.show(RadarView.Map) }
    commands += AskCommand(stringResource(R.string.radar_title), go) { moves.show(RadarView.Radar) }

    val change = stringResource(R.string.command_window)
    RadarWindow.entries.forEach { window ->
        commands += AskCommand(stringResource(R.string.command_show_window, windowLabel(window)), change) { actions.onWindow(window) }
    }
    commands += AskCommand(stringResource(R.string.radar_refresh), change) { actions.onRefresh() }
    return commands
}
