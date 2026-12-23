package io.github.darkpandawarrior.threatwatch.feature.insights

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.darkpandawarrior.threatwatch.core.domain.insight.EntityField
import io.github.darkpandawarrior.threatwatch.core.domain.insight.topValues
import io.github.darkpandawarrior.threatwatch.core.domain.map.countryHeat
import io.github.darkpandawarrior.threatwatch.feature.insights.map.Command

/** What a command does to the Radar tab itself; everything else is in [RadarActions]. */
internal class TabMoves(
    val pickCountry: (String) -> Unit,
    val show: (RadarView) -> Unit,
    val pause: (id: String, name: String, paused: Boolean) -> Unit,
)

/**
 * Everything the command bar can do right now, in the order it is listed before anything is typed. Names come
 * from the stories of the window on screen; subscriptions from the list the radar already reads.
 */
@Composable
internal fun radarCommands(
    state: RadarState,
    actions: RadarActions,
    moves: TabMoves,
): List<Command> {
    val sample = (state.current as? Half.Loaded)?.sample
    val countries = remember(sample) { countryHeat(sample?.stories.orEmpty()) }
    val commands = mutableListOf<Command>()

    val country = stringResource(R.string.radar_kind_country)
    countries.forEach { held ->
        val counted = pluralStringResource(R.plurals.radar_total, held.count, held.count)
        commands += Command(held.name, "$country, $counted") { moves.pickCountry(held.name) }
    }

    val go = stringResource(R.string.command_go)
    commands += Command(stringResource(R.string.map_title), go) { moves.show(RadarView.Map) }
    commands += Command(stringResource(R.string.radar_title), go) { moves.show(RadarView.Radar) }
    AppScreen.entries.forEach { screen ->
        val title =
            stringResource(
                when (screen) {
                    AppScreen.Feed -> R.string.command_feed
                    AppScreen.Subscriptions -> R.string.command_subscriptions
                    AppScreen.NewSubscription -> R.string.command_new_subscription
                    AppScreen.Settings -> R.string.command_settings
                },
            )
        commands += Command(title, go) { actions.onGoTo(screen) }
    }

    val change = stringResource(R.string.command_window)
    RadarWindow.entries.forEach { window ->
        commands += Command(stringResource(R.string.command_show_window, windowLabel(window)), change) { actions.onWindow(window) }
    }
    commands += Command(stringResource(R.string.radar_refresh), change) { actions.onRefresh() }

    val subscription = stringResource(R.string.command_subscription)
    state.subscriptions.orEmpty().forEach { held ->
        val pause = if (held.isPaused) R.string.command_resume else R.string.command_pause
        commands += Command(stringResource(pause, held.name), subscription) { moves.pause(held.id, held.name, !held.isPaused) }
        commands += Command(stringResource(R.string.command_open, held.name), subscription) { actions.onOpenSubscription(held.id) }
    }

    val kinds =
        listOf(
            EntityField.Actor to stringResource(R.string.radar_kind_actor),
            EntityField.Malware to stringResource(R.string.radar_kind_malware),
            EntityField.Cve to stringResource(R.string.radar_kind_cve),
        )
    kinds.forEach { (field, kind) ->
        val names = remember(sample, field) { topValues(sample?.stories.orEmpty(), field) }
        names.forEach { named ->
            val counted = pluralStringResource(R.plurals.radar_total, named.stories, named.stories)
            commands += Command(named.name, "$kind, $counted") { actions.onOpenValue(field, named.name) }
        }
    }
    return commands
}
