package io.github.darkpandawarrior.threatwatch.feature.insights

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpIconButton
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpItem
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ChipOption
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ErrorState
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionChipRow
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionLabel
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SkeletonBlock
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.GrowBar
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.RadarBlip
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.RadarSweep
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.WakeMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.GuardWatching
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThreatColors
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Change
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Comparison
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Coverage
import io.github.darkpandawarrior.threatwatch.core.domain.insight.EntityField
import io.github.darkpandawarrior.threatwatch.core.domain.insight.ValueCount
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Watch
import io.github.darkpandawarrior.threatwatch.core.domain.map.CountryHeat
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import java.text.NumberFormat
import java.time.ZoneId

/** How many rows a section shows before "Show all". */
private const val SHOWN = 5

private val SHORT_WINDOW = 600.dp
private val SCOPE_HEIGHT = 180.dp
private val GUARD_WIDTH = 96.dp
private val GUARD_HEIGHT = 116.dp
private const val LARGE_TEXT = 2f
private const val BLIPS = 8

/** Wider than this and a row's words are too far from where the eye starts, so the margins grow instead. */
private val MAX_CONTENT_WIDTH = 640.dp

/** What the radar's controls do. The defaults do nothing, for tests and previews. */
internal data class RadarActions(
    val onWindow: (RadarWindow) -> Unit = {},
    val onField: (EntityField) -> Unit = {},
    val onShowAllRows: () -> Unit = {},
    val onShowAllValues: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRetryCurrent: () -> Unit = {},
    val onRetryPrevious: () -> Unit = {},
    val onOpenValue: (EntityField, String) -> Unit = { _, _ -> },
    val onWatch: (EntityField, String) -> Unit = { _, _ -> },
    val onOpenSubscription: (String) -> Unit = {},
    val onOpenSubscriptions: () -> Unit = {},
    val onOpenStory: (StoryCard) -> Unit = {},
    val onSeeCountry: (CountryHeat) -> Unit = {},
    val onWatchCountry: (CountryHeat) -> Unit = {},
    val onSetPaused: (id: String, paused: Boolean) -> Unit = { _, _ -> },
    val onPauseFailureShown: (id: String) -> Unit = {},
    val onGoTo: (AppScreen) -> Unit = {},
)

/**
 * The radar tab. [onOpenValue] shows the stories behind a row, as feed filters that carry the window;
 * [onWatch] opens the editor filled in with one name.
 */
@Composable
fun RadarDestination(
    onOpenValue: (FeedFilters) -> Unit,
    onWatch: (Watch) -> Unit,
    onOpenSubscription: (String) -> Unit,
    onOpenSubscriptions: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenStory: (StoryCard) -> Unit = {},
    onGoTo: (AppScreen) -> Unit = {},
    viewModel: RadarViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // New numbers bring the sweep back to full rate.
    WakeMotion(state.current.hashCode())
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshSubscriptions()
        onPauseOrDispose {}
    }
    RadarHome(
        state = state,
        zone = ZoneId.systemDefault(),
        actions =
            RadarActions(
                onWindow = viewModel::onWindow,
                onField = viewModel::onField,
                onShowAllRows = viewModel::onShowAllRows,
                onShowAllValues = viewModel::onShowAllValues,
                onRefresh = viewModel::refresh,
                onRetryCurrent = viewModel::retryCurrent,
                onRetryPrevious = viewModel::retryPrevious,
                onOpenValue = { field, name -> onOpenValue(storiesAbout(field, name, state.from, state.to)) },
                onWatch = { field, name -> onWatch(watchFor(field, name)) },
                onOpenSubscription = onOpenSubscription,
                onOpenSubscriptions = onOpenSubscriptions,
                onOpenStory = onOpenStory,
                onSeeCountry = { onOpenValue(storiesTargeting(it.spellings, state.from, state.to)) },
                onWatchCountry = { onWatch(watchTargeting(it.spellings)) },
                onSetPaused = viewModel::setPaused,
                onPauseFailureShown = viewModel::onPauseFailureShown,
                onGoTo = onGoTo,
            ),
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RadarScreen(
    state: RadarState,
    zone: ZoneId,
    actions: RadarActions,
    modifier: Modifier = Modifier,
    title: @Composable () -> Unit = { Text(stringResource(R.string.radar_title), Modifier.semantics { heading() }) },
    topActions: @Composable RowScope.() -> Unit = {},
    belowTitle: @Composable () -> Unit = {},
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = title,
                    actions = {
                        topActions()
                        TextButton(onClick = actions.onRefresh) { Text(stringResource(R.string.radar_refresh)) }
                        RadarHelpButton()
                    },
                )
                belowTitle()
            }
        },
    ) { inner ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(inner)) {
            // Padding and not a narrower list, so a swipe in the margin of a wide screen still scrolls.
            val side = maxOf(DesignTokens.Spacing.screen, (maxWidth - MAX_CONTENT_WIDTH) / 2)
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = side, end = side, bottom = DesignTokens.Spacing.xxl),
            ) {
                item(key = "window") { WindowChips(state.window, actions.onWindow) }
                item(key = "range") { RangeLines(state, zone) }
                item(key = "scope") { Scope(state) }
                newOrUp(state, actions)
                mostReported(state, actions)
            }
        }
    }
}

@Composable
private fun RadarHelpButton() {
    HelpIconButton(
        title = stringResource(R.string.radar_title),
        items =
            listOf(
                HelpItem(stringResource(R.string.radar_help_sweep_heading), stringResource(R.string.radar_help_sweep_body)),
                HelpItem(stringResource(R.string.radar_help_rise_heading), stringResource(R.string.radar_help_rise_body)),
                HelpItem(stringResource(R.string.radar_help_before_heading), stringResource(R.string.radar_help_before_body)),
                HelpItem(stringResource(R.string.radar_help_limits_heading), stringResource(R.string.radar_help_limits_body)),
            ),
    )
}

@Composable
internal fun windowLabel(window: RadarWindow): String =
    stringResource(
        when (window) {
            RadarWindow.Day -> R.string.radar_window_day
            RadarWindow.Week -> R.string.radar_window_week
            RadarWindow.Month -> R.string.radar_window_month
        },
    )

@Composable
internal fun WindowChips(
    selected: RadarWindow,
    onWindow: (RadarWindow) -> Unit,
) {
    val options = RadarWindow.entries.map { ChipOption(it.name, windowLabel(it)) }
    SectionChipRow(options, selected.name, { key -> key?.let { onWindow(RadarWindow.valueOf(it)) } }, Modifier.outdent())
}

@Composable
private fun RangeLines(
    state: RadarState,
    zone: ZoneId,
) {
    val locale = LocalConfiguration.current.locales[0]
    Column(Modifier.padding(vertical = DesignTokens.Spacing.s)) {
        Text(
            stringResource(
                R.string.radar_range,
                formatMoment(state.from, zone, locale),
                formatMoment(state.to, zone, locale),
                zoneName(zone, state.to, locale),
            ),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

/**
 * The radar, sweeping over the names of this window sized by their stories, the guard watching it, and the total
 * counting to what it is now with the earlier total beside it. A short window keeps the numbers only.
 */
@Composable
private fun Scope(state: RadarState) {
    val total = (state.current as? Half.Loaded)?.sample?.serverCount
    val before = (state.previous as? Half.Loaded)?.sample?.serverCount
    val tall = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } >= SHORT_WINDOW
    Column(Modifier.padding(bottom = DesignTokens.Spacing.l), verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
        if (tall && total != null) {
            val standing = state.rows.mapTo(HashSet()) { it.standout.name }
            val blips =
                state.values.take(BLIPS).map {
                    RadarBlip(it.stories, if (it.name in standing) ThreatColors.warning else MaterialTheme.colorScheme.primary, it.name)
                }
            Row(verticalAlignment = Alignment.Bottom) {
                RadarSweep(
                    blips,
                    pluralStringResource(R.plurals.radar_sweep, blips.size, blips.size),
                    Modifier.weight(1f).height(SCOPE_HEIGHT).testTag("radar-sweep"),
                )
                if (LocalDensity.current.fontScale < LARGE_TEXT) GuardWatching(Modifier.size(GUARD_WIDTH, GUARD_HEIGHT))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m), verticalAlignment = Alignment.CenterVertically) {
            if (total != null) {
                val said = pluralStringResource(R.plurals.radar_total, total, total)
                Text(
                    NumberFormat.getIntegerInstance().format(total),
                    style = MaterialTheme.typography.displayMedium,
                    maxLines = 1,
                    modifier = Modifier.semantics { contentDescription = said },
                )
            }
            Column(Modifier.weight(1f)) {
                if (total != null) Note(pluralStringResource(R.plurals.radar_reported, total), Modifier.clearAndSetSemantics { })
                if (before != null) Note(pluralStringResource(R.plurals.radar_total_before, before, before, windowLabel(state.window)))
            }
        }
    }
}

private fun LazyListScope.newOrUp(
    state: RadarState,
    actions: RadarActions,
) {
    item(key = "new-heading") { SectionLabel(stringResource(R.string.radar_new_or_up)) }
    val comparison = state.comparison
    when {
        state.current == Half.Failed ->
            item(key = "current-failed") { Failed(stringResource(R.string.radar_failed), actions.onRetryCurrent) }
        state.previous == Half.Failed ->
            item(key = "previous-failed") { Failed(stringResource(R.string.radar_earlier_failed), actions.onRetryPrevious) }
        comparison == null -> item(key = "new-loading") { Loading() }
        comparison is Comparison.Compared && state.rows.isNotEmpty() -> {
            val shown = if (state.allRows) state.rows else state.rows.take(SHOWN)
            // One scale for every bar in the section, so two rows can be compared.
            val most = shown.maxOf { maxOf(it.standout.now, it.standout.before) }
            items(shown, key = { "row-${it.standout.field}-${it.standout.name}" }) { StandoutRow(it, most, state.window, actions) }
            if (shown.size < state.rows.size) item(key = "all-rows") { ShowAll(actions.onShowAllRows) }
        }
        else -> item(key = "no-rows") { NoRows(comparison, state, actions.onRefresh) }
    }
}

/** Why there is nothing to list, always saying which of the reasons it is. */
@Composable
private fun NoRows(
    comparison: Comparison,
    state: RadarState,
    onRefresh: () -> Unit,
) {
    val span = windowLabel(state.window)
    val words =
        when (comparison) {
            is Comparison.Compared -> stringResource(R.string.radar_nothing_stands_out, span)
            Comparison.NothingBefore -> stringResource(R.string.radar_nothing_before, span)
            is Comparison.TooFewBefore ->
                pluralStringResource(R.plurals.radar_too_few, comparison.stories, comparison.stories, span)
            is Comparison.TooMany -> {
                val count = comparison.count
                // The count is the earlier window's when this one was small enough.
                val ofThisWindow = (state.current as? Half.Loaded)?.sample?.serverCount == count
                if (ofThisWindow) {
                    pluralStringResource(R.plurals.radar_too_many, count, count)
                } else {
                    pluralStringResource(R.plurals.radar_too_many_before, count, count, span)
                }
            }
            Comparison.Changed -> stringResource(R.string.radar_changed)
        }
    Column {
        Note(words, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (comparison == Comparison.Changed) {
            TextButton(onClick = onRefresh, modifier = Modifier.alignWithText()) { Text(stringResource(R.string.radar_refresh)) }
        }
    }
}

@Composable
private fun StandoutRow(
    row: RadarRow,
    most: Int,
    window: RadarWindow,
    actions: RadarActions,
) {
    val found = row.standout
    val span = windowLabel(window)
    // A technique id on its own does not say what kind of thing it is.
    val named = if (found.field == EntityField.Technique) stringResource(R.string.radar_technique_named, found.name) else found.name
    val sentence =
        when (found.change) {
            Change.New -> pluralStringResource(R.plurals.radar_new, found.now, named, found.now, span)
            Change.Up -> pluralStringResource(R.plurals.radar_up, found.now, named, found.now, found.before, span)
        }
    Column(Modifier.fillMaxWidth()) {
        Tappable(stringResource(R.string.radar_open_value, found.name), { actions.onOpenValue(found.field, found.name) }) {
            Text(highlight(sentence, found.name), style = MaterialTheme.typography.bodyLarge)
            // Now over before. The sentence above has both numbers.
            GrowBar(found.now / most.coerceAtLeast(1).toFloat(), Modifier.padding(top = DesignTokens.Spacing.s).testTag("bar-now"))
            // Nothing before has no bar: an empty one reads as a fault.
            if (found.before == 0) {
                Text(
                    stringResource(R.string.radar_new_tag),
                    Modifier.padding(top = DesignTokens.Spacing.xs),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                GrowBar(
                    found.before / most.coerceAtLeast(1).toFloat(),
                    Modifier.padding(top = DesignTokens.Spacing.xs).testTag("bar-before"),
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            if (found.alsoNamed.isNotEmpty()) {
                Note(stringResource(R.string.radar_also, found.alsoNamed.joinToString { it.second }))
            }
        }
        when (val coverage = row.coverage) {
            Coverage.Silent -> Unit
            Coverage.Uncovered -> {
                val count = found.stories.size
                val watch = stringResource(R.string.radar_watch_value, found.name)
                Note(pluralStringResource(R.plurals.radar_uncovered, count, count))
                TextButton(
                    onClick = { actions.onWatch(found.field, found.name) },
                    // Several rows have this button; TalkBack needs to say which name each one watches.
                    modifier = Modifier.alignWithText().semantics { contentDescription = watch },
                ) { Text(stringResource(R.string.radar_watch)) }
            }
            is Coverage.PausedOnly -> {
                val only = coverage.by.singleOrNull()
                if (only != null) {
                    Note(stringResource(R.string.radar_paused_one, only.name))
                    TextButton(onClick = { actions.onOpenSubscription(only.id) }, modifier = Modifier.alignWithText()) {
                        Text(stringResource(R.string.radar_open_subscription))
                    }
                } else {
                    Note(stringResource(R.string.radar_paused_many))
                    TextButton(onClick = actions.onOpenSubscriptions, modifier = Modifier.alignWithText()) {
                        Text(stringResource(R.string.radar_open_subscriptions))
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

private fun LazyListScope.mostReported(
    state: RadarState,
    actions: RadarActions,
) {
    // A failed window already says so above, with the retry.
    if (state.current == Half.Failed) return
    item(key = "most-heading") {
        SectionLabel(stringResource(R.string.radar_most_reported), Modifier.padding(top = DesignTokens.Spacing.l))
    }
    item(key = "kinds") { KindChips(state.field, actions.onField) }
    val sample = (state.current as? Half.Loaded)?.sample
    if (sample == null) {
        item(key = "most-loading") { Loading() }
        return
    }
    val loaded = sample.stories.distinctBy { it.activityKey }.size
    if (loaded < sample.serverCount) {
        item(key = "sample") { Note(stringResource(R.string.radar_sample, loaded, sample.serverCount)) }
    }
    if (state.values.isEmpty()) {
        item(key = "none-named") { Note(stringResource(R.string.radar_none_named)) }
        return
    }
    val shown = if (state.allValues) state.values else state.values.take(SHOWN)
    val most = shown.maxOf { it.stories }
    items(shown, key = { "value-${state.field}-${it.name}" }) { ValueRow(it, most, state.field, actions.onOpenValue) }
    if (shown.size < state.values.size) item(key = "all-values") { ShowAll(actions.onShowAllValues) }
}

@Composable
private fun KindChips(
    selected: EntityField,
    onField: (EntityField) -> Unit,
) {
    val options =
        RadarFields.map { field ->
            ChipOption(
                field.name,
                stringResource(
                    when (field) {
                        EntityField.Actor -> R.string.radar_kind_actor
                        EntityField.Malware -> R.string.radar_kind_malware
                        EntityField.Cve -> R.string.radar_kind_cve
                        EntityField.Technique -> R.string.radar_kind_technique
                        EntityField.Sector -> R.string.radar_kind_sector
                        EntityField.Country -> R.string.radar_kind_country
                        EntityField.Vendor, EntityField.Product, EntityField.Tool -> error("not offered: $field")
                    },
                ),
            )
        }
    SectionChipRow(options, selected.name, { key -> key?.let { onField(EntityField.valueOf(it)) } }, Modifier.outdent())
}

@Composable
private fun ValueRow(
    value: ValueCount,
    most: Int,
    field: EntityField,
    onOpenValue: (EntityField, String) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Tappable(stringResource(R.string.radar_open_value, value.name), { onOpenValue(field, value.name) }) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    value.name,
                    Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyLarge,
                )
                Note(pluralStringResource(R.plurals.radar_total, value.stories, value.stories))
            }
            GrowBar(value.stories / most.coerceAtLeast(1).toFloat(), Modifier.padding(top = DesignTokens.Spacing.s).testTag("bar-named"))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** A row that opens stories: at least 48dp high and read as one button. */
@Composable
private fun Tappable(
    onClickLabel: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(vertical = DesignTokens.Spacing.m),
        verticalArrangement = Arrangement.Center,
    ) { content() }
}

/**
 * For the shared chip row, which keeps its own screen margin: widens it by that much on each side, so the chips
 * line up with the text around them.
 */
private fun Modifier.outdent() =
    layout { measurable, constraints ->
        val margin = DesignTokens.Spacing.screen.roundToPx()
        val placeable = measurable.measure(constraints.offset(horizontal = margin * 2))
        layout(placeable.width - margin * 2, placeable.height) { placeable.placeRelative(-margin, 0) }
    }

/** A text button pads its label; this takes that back so the label starts in line with the text above it. */
private fun Modifier.alignWithText() = offset(x = -ButtonDefaults.TextButtonContentPadding.calculateLeftPadding(LayoutDirection.Ltr))

/** The name in the colour that means it can be acted on. */
@Composable
private fun highlight(
    sentence: String,
    name: String,
): AnnotatedString {
    val colour = MaterialTheme.colorScheme.primary
    val at = sentence.indexOf(name)
    if (at < 0) return AnnotatedString(sentence)
    return buildAnnotatedString {
        append(sentence.substring(0, at))
        withStyle(SpanStyle(color = colour)) { append(name) }
        append(sentence.substring(at + name.length))
    }
}

@Composable
private fun Note(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

/** The shared error state without its picture, sized to sit inside the list. */
@Composable
private fun Failed(
    message: String,
    onRetry: () -> Unit,
) {
    ErrorState(message, onRetry = onRetry, retryLabel = stringResource(R.string.radar_retry), illustration = null)
}

@Composable
private fun ShowAll(onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.alignWithText()) { Text(stringResource(R.string.radar_show_all)) }
}

@Composable
private fun Loading() {
    val label = stringResource(R.string.radar_loading)
    Column(
        Modifier.padding(vertical = DesignTokens.Spacing.s).semantics(mergeDescendants = true) { contentDescription = label },
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
    ) {
        repeat(3) { SkeletonBlock(Modifier.fillMaxWidth().height(48.dp)) }
    }
}
