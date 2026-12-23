package io.github.darkpandawarrior.threatwatch.feature.insights.map

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.fadeMoreToScroll
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ErrorState
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionLabel
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.GrowBar
import io.github.darkpandawarrior.threatwatch.core.domain.map.CountryHeat
import io.github.darkpandawarrior.threatwatch.core.domain.map.Replay
import io.github.darkpandawarrior.threatwatch.core.domain.map.countryHeat
import io.github.darkpandawarrior.threatwatch.core.domain.map.named
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.feature.insights.Half
import io.github.darkpandawarrior.threatwatch.feature.insights.R
import io.github.darkpandawarrior.threatwatch.feature.insights.RadarActions
import io.github.darkpandawarrior.threatwatch.feature.insights.RadarState
import io.github.darkpandawarrior.threatwatch.feature.insights.WindowChips
import io.github.darkpandawarrior.threatwatch.feature.insights.formatMoment
import io.github.darkpandawarrior.threatwatch.feature.insights.windowLabel
import io.github.darkpandawarrior.threatwatch.feature.insights.zoneName
import java.time.ZoneId

/** From this width the map and the list sit side by side. */
private val TWO_PANES_FROM = 600.dp

/** The map box. The world spreads its rows to fill it, with room left for halos and names at the edges. */
private const val MAP_ASPECT = 1.4f

/** In two panes, from this height the map takes a larger share of it. */
private val TALL_FROM = 600.dp

/** How many names the screen reader hears from the picture itself; the list under it has them all. */
private const val SAID = 3

/** The list pane's share of a wide screen, and how much of a tall one the card may cover. */
private const val CARD_SHARE = 1f / 2.4f
private const val CARD_HEIGHT = 0.6f

/**
 * The threat map: where the stories of the window are aimed. [picked] is the country the reader chose, by the
 * name it is listed under.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ThreatMapScreen(
    state: RadarState,
    zone: ZoneId,
    actions: RadarActions,
    picked: String?,
    onPick: (String?) -> Unit,
    modifier: Modifier = Modifier,
    title: @Composable () -> Unit = { MapTitle() },
    topActions: @Composable RowScope.() -> Unit = {},
    belowTitle: @Composable () -> Unit = {},
) {
    val sample = (state.current as? Half.Loaded)?.sample
    val whole = remember(sample) { countryHeat(sample?.stories.orEmpty()) }
    val selected = picked?.let { whole.named(it) }
    // Set when the window holds more stories than the map counted, so no number passes for the window's total.
    val newest = sample?.let { held -> held.stories.distinctBy { it.activityKey }.size.takeIf { it < held.serverCount } }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(title = title, actions = topActions)
                belowTitle()
            }
        },
    ) { inner ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(inner)) {
            val twoPanes = maxWidth >= TWO_PANES_FROM
            val list = rememberLazyListState()
            // On one column a country picked far down the list brings the map back, to be seen flying to it.
            LaunchedEffect(picked, selected != null, twoPanes) { if (selected != null && !twoPanes) list.animateScrollToItem(0) }
            if (!twoPanes) {
                LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = DesignTokens.Spacing.xxl)) {
                    item(key = "hero") { MapHero(state, zone, whole, selected, actions, onPick) }
                    countries(state, whole, newest, selected, onPick)
                }
            } else {
                // A tall window has room for more map above the bar, the headline and the key.
                val mapHeight = maxHeight * if (maxHeight > TALL_FROM) 0.6f else 0.5f
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1.4f).fillMaxHeight().background(panelColor()).verticalScroll(rememberScrollState())) {
                        MapHero(state, zone, whole, selected, actions, onPick, Modifier, mapHeight.coerceAtLeast(160.dp))
                    }
                    LazyColumn(Modifier.weight(1f).fillMaxSize(), contentPadding = PaddingValues(bottom = DesignTokens.Spacing.xxl)) {
                        countries(state, whole, newest, selected, onPick)
                    }
                }
            }
            if (selected != null) {
                BackHandler { onPick(null) }
                CountryCard(
                    country = selected,
                    span = windowLabel(state.window),
                    newest = newest,
                    onSee = { actions.onSeeCountry(selected) },
                    onWatch = { actions.onWatchCountry(selected) },
                    onClose = { onPick(null) },
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .fillMaxWidth(if (twoPanes) CARD_SHARE else 1f)
                            .heightIn(max = maxHeight * if (twoPanes) 1f else CARD_HEIGHT)
                            .padding(DesignTokens.Spacing.s),
                )
            }
        }
    }
}

@Composable
internal fun MapTitle() {
    Text(stringResource(R.string.map_title), Modifier.semantics { heading() })
}

/** The dark (or daylight) panel with the numbers and the map. It runs to both edges. */
@Composable
private fun MapHero(
    state: RadarState,
    zone: ZoneId,
    whole: List<CountryHeat>,
    selected: CountryHeat?,
    actions: RadarActions,
    onPick: (String?) -> Unit,
    modifier: Modifier = Modifier,
    mapHeight: Dp = Dp.Unspecified,
) {
    val sample = (state.current as? Half.Loaded)?.sample
    val replay = remember(sample, state.from, state.to) { Replay(sample?.stories.orEmpty(), state.from, state.to) }
    val time = rememberReplayState(replay, state.window, zone)
    // Recomposes when another story shows, not on every frame of a replay.
    val shown by remember(replay, time, zone) { derivedStateOf { replay.shownAt(time.position, zone) } }
    val past = remember(replay, shown) { replay.stories.take(shown) }
    val heat = remember(past) { countryHeat(past) }
    val locale = LocalConfiguration.current.locales[0]
    // To the hour, so the date does not change on every frame either. Null when the whole window is shown.
    val upTo by remember(replay, time, zone) {
        derivedStateOf {
            if (time.position >= 1f) null else replay.hourAt(time.position, zone)
        }
    }
    val moment = upTo?.let { stringResource(R.string.map_up_to, formatMoment(it, zone, locale), zoneName(zone, it, locale)) }
    val said = moment ?: stringResource(R.string.map_whole_window)
    Column(modifier.fillMaxWidth().background(panelColor()).padding(bottom = DesignTokens.Spacing.m)) {
        Box(Modifier.padding(horizontal = DesignTokens.Spacing.screen)) { WindowChips(state.window, actions.onWindow) }
        Counter(state, zone, heat.size, sample?.let { shown }, moment)
        WorldDotMap(
            heat = heat,
            most = whole.maxOfOrNull { it.count } ?: 1,
            latest = past.lastOrNull(),
            selected = selected,
            description = mapDescription(heat),
            onPick = { onPick(it?.name) },
            modifier = Modifier.fillMaxWidth().then(if (mapHeight.isSpecified) Modifier.height(mapHeight) else Modifier.aspectRatio(MAP_ASPECT)),
        )
        Column(Modifier.padding(horizontal = DesignTokens.Spacing.screen), verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
            if (sample != null && replay.stories.isNotEmpty()) ReplayBar(replay, time, state.window, { said }, Modifier.fillMaxWidth())
            Status(state, whole, replay.stories, actions)
            past.lastOrNull()?.let { Headline(it, actions) }
            Legend(whole)
        }
    }
}

/** The sea: the night watch's darkest surface, or a pale daylight one. */
@Composable
private fun panelColor(): Color =
    if (isDarkTheme()) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.surfaceContainerLow

@Composable
private fun mapDescription(heat: List<CountryHeat>): String {
    if (heat.isEmpty()) return stringResource(R.string.map_description_empty)
    val top = heat.take(SAID).map { pluralStringResource(R.plurals.map_country_said, it.count, it.name, it.count) }
    return pluralStringResource(R.plurals.map_description, heat.size, heat.size, top.joinToString())
}

/** The number of stories and of targeted countries, and the times they were published between. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Counter(
    state: RadarState,
    zone: ZoneId,
    countries: Int,
    stories: Int?,
    moment: String?,
) {
    val locale = LocalConfiguration.current.locales[0]
    Column(Modifier.padding(horizontal = DesignTokens.Spacing.screen)) {
        if (stories != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.l)) {
                Figure(stories, pluralStringResource(R.plurals.map_stories, stories))
                Figure(countries, pluralStringResource(R.plurals.map_countries, countries))
            }
        }
        Text(
            moment ?: stringResource(
                R.string.radar_range,
                formatMoment(state.from, zone, locale),
                formatMoment(state.to, zone, locale),
                zoneName(zone, state.to, locale),
            ),
            style = MaterialTheme.typography.labelMedium,
            fontFamily = FontFamily.Monospace,
            color = if (moment == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun Figure(
    number: Int,
    words: String,
) {
    Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
        Text(
            number.toString(),
            Modifier.alignByBaseline(),
            style = MaterialTheme.typography.displaySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(words, Modifier.alignByBaseline(), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Loading, a failure, nothing to show, or a part of the window: said in words under the map. */
@Composable
private fun Status(
    state: RadarState,
    heat: List<CountryHeat>,
    stories: List<Story>,
    actions: RadarActions,
) {
    val sample = (state.current as? Half.Loaded)?.sample
    if (state.current == Half.Failed) {
        ErrorState(
            stringResource(
                when {
                    state.signedOut -> R.string.map_signed_out
                    state.offline -> R.string.map_offline
                    else -> R.string.radar_failed
                },
            ),
            onRetry = actions.onRetryCurrent,
            retryLabel = stringResource(R.string.radar_retry),
            illustration = null,
        )
        return
    }
    val partial = sample != null && stories.size < sample.serverCount
    val words =
        when {
            sample == null -> stringResource(R.string.map_loading)
            stories.isEmpty() -> stringResource(R.string.map_no_stories)
            heat.isEmpty() && partial -> stringResource(R.string.map_no_countries_partial, stories.size)
            heat.isEmpty() -> stringResource(R.string.map_no_countries)
            else -> null
        }
    if (words != null) Note(words, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    if (sample != null && partial) {
        Note(stringResource(R.string.map_partial, stories.size, sample.serverCount))
    }
    if (state.signedOut && sample != null) Note(stringResource(R.string.map_signed_out_kept))
}

/** The newest story shown, opening it. */
@Composable
private fun Headline(
    story: Story,
    actions: RadarActions,
) {
    val color = categoryColors(listOf(story.sectionLabel)).getValue(story.sectionLabel)
    val open = stringResource(R.string.map_open_story)
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = open, role = Role.Button) { actions.onOpenStory(story.toCard()) }
            .heightIn(min = 48.dp)
            .padding(vertical = DesignTokens.Spacing.xs),
    ) {
        Text(story.sectionLabel, color = color, style = MaterialTheme.typography.labelMedium)
        Text(story.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** What each colour on the map means, for the categories on it: one row, which fades where it scrolls to the rest. */
@Composable
private fun Legend(heat: List<CountryHeat>) {
    val colors = categoryColors(heat.map { it.category }.distinct().sorted())
    val scroll = rememberScrollState()
    Row(
        Modifier.fillMaxWidth().testTag("colour-key").fadeMoreToScroll(scroll).horizontalScroll(scroll),
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m),
    ) {
        colors.forEach { (category, color) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
            ) {
                Dot(color)
                Text(category, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun Dot(color: Color) {
    Box(Modifier.size(10.dp).background(color, CircleShape))
}

@Composable
internal fun Note(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

/** Every targeted country as a row: the whole map in words. */
private fun LazyListScope.countries(
    state: RadarState,
    heat: List<CountryHeat>,
    newest: Int?,
    selected: CountryHeat?,
    onPick: (String?) -> Unit,
) {
    if (heat.isEmpty()) return
    val most = heat.maxOf { it.count }
    item(key = "countries-heading") {
        SectionLabel(
            if (newest == null) stringResource(R.string.map_countries_heading) else stringResource(R.string.map_countries_heading_partial, newest),
            Modifier.padding(start = DesignTokens.Spacing.screen, end = DesignTokens.Spacing.screen, top = DesignTokens.Spacing.l),
        )
    }
    items(heat, key = { "country-${it.name}" }) { CountryRow(it, most, it == selected) { onPick(it.name) } }
}

@Composable
private fun CountryRow(
    country: CountryHeat,
    most: Int,
    chosen: Boolean,
    onClick: () -> Unit,
) {
    val color = categoryColors(listOf(country.category)).getValue(country.category)
    val counted = pluralStringResource(R.plurals.radar_total, country.count, country.count)
    val show = stringResource(R.string.map_show_country, country.name)
    Column(
        Modifier
            .fillMaxWidth()
            .background(if (chosen) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
            .clickable(onClickLabel = show, role = Role.Button, onClick = onClick)
            .semantics { selected = chosen }
            .heightIn(min = 48.dp)
            .padding(horizontal = DesignTokens.Spacing.screen, vertical = DesignTokens.Spacing.s),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s), verticalAlignment = Alignment.CenterVertically) {
            Dot(color)
            Text(country.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(
                country.count.toString(),
                Modifier.semantics { contentDescription = counted },
                style = MaterialTheme.typography.titleMedium,
                fontFamily = FontFamily.Monospace,
            )
        }
        GrowBar(country.count / most.toFloat(), color = color)
        Text(country.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (country.place == null) Note(stringResource(R.string.map_no_position))
    }
}
