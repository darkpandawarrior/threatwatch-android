package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ActiveFilter
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.CollapsibleSection
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.FilterSheetScaffold
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SearchPickerSheet
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.ExpressiveLoadingIndicator
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.userMessage
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.TlpColors
import io.github.darkpandawarrior.threatwatch.core.model.Confidence
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.PublishedRange
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What the type-ahead picker shows: the field being picked (null when closed), the typed text and the answer. */
data class PickerUi(
    val field: FilterField? = null,
    val query: String = "",
    val options: PickerState = PickerState.Loading,
)

/** The categories belong to the section chips above the list, so the sheet does not offer them a second time. */
private val SHEET_FIELDS = FilterField.entries - FilterField.Categories

private val TLP_CHOICES = Tlp.entries - Tlp.Unknown

private val PRESETS =
    listOf(
        PublishedRange.Within(Duration.ofHours(24)) to R.string.feed_filter_last_day,
        PublishedRange.Within(Duration.ofDays(7)) to R.string.feed_filter_last_week,
        PublishedRange.Within(Duration.ofDays(30)) to R.string.feed_filter_last_month,
    )

/**
 * The feed's filter sheet. Every choice applies at once, so the button under it can say how many stories match;
 * [matches] is null while that number is not known.
 */
@Composable
internal fun FeedFilterSheet(
    filters: FeedFilters,
    matches: Int?,
    onFiltersChange: (FeedFilters) -> Unit,
    picker: PickerUi,
    onPicker: (PickerEvent) -> Unit,
    onDismiss: () -> Unit,
) {
    var pickingDates by rememberSaveable { mutableStateOf(false) }
    FilterSheetScaffold(
        title = stringResource(R.string.feed_filter_title),
        onDismiss = onDismiss,
        onClearAll = { onFiltersChange(FeedFilters()) },
        onApply = onDismiss,
        applyLabel = applyLabel(matches),
        clearEnabled = !filters.isEmpty,
    ) {
        FeedFilterBody(filters, onFiltersChange, onOpenPicker = { onPicker(PickerEvent.Open(it)) }, onPickDates = { pickingDates = true })
    }
    if (pickingDates) {
        DateRangeDialog(
            current = filters.published,
            onPicked = {
                onFiltersChange(filters.copy(published = it))
                pickingDates = false
            },
            onDismiss = { pickingDates = false },
        )
    }
    picker.field?.let { field -> EntityPickerSheet(field, picker, filters, onFiltersChange, onPicker) }
}

@Composable
internal fun applyLabel(matches: Int?): String =
    if (matches == null) stringResource(R.string.feed_filter_show) else pluralStringResource(R.plurals.feed_filter_show_count, matches, matches)

/** The sheet's scrolling body. */
@Composable
internal fun ColumnScope.FeedFilterBody(
    filters: FeedFilters,
    onFiltersChange: (FeedFilters) -> Unit,
    onOpenPicker: (FilterField) -> Unit,
    onPickDates: () -> Unit,
) {
    var dateOpen by rememberSaveable { mutableStateOf(true) }
    var tlpOpen by rememberSaveable { mutableStateOf(false) }
    var confidenceOpen by rememberSaveable { mutableStateOf(false) }
    var entitiesOpen by rememberSaveable { mutableStateOf(false) }

    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(
                value = filters.ransomware == true,
                role = Role.Switch,
                onValueChange = { onFiltersChange(filters.copy(ransomware = if (it) true else null)) },
            ).heightIn(min = 48.dp)
            .padding(horizontal = DesignTokens.Spacing.screen, vertical = DesignTokens.Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m),
    ) {
        Text(stringResource(R.string.feed_filter_ransomware), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Switch(checked = filters.ransomware == true, onCheckedChange = null)
    }

    val range = filters.published
    val rangeLabel = publishedLabel(range)
    CollapsibleSection(
        stringResource(R.string.feed_filter_published),
        dateOpen,
        { dateOpen = it },
        summary = rangeLabel,
    ) {
        Chips {
            Choice(stringResource(R.string.feed_filter_any_time), range == PublishedRange.AnyTime) {
                onFiltersChange(filters.copy(published = PublishedRange.AnyTime))
            }
            PRESETS.forEach { (preset, label) ->
                Choice(stringResource(label), range == preset) { onFiltersChange(filters.copy(published = preset)) }
            }
            val custom = range is PublishedRange.Between
            Choice(if (custom) rangeLabel.orEmpty() else stringResource(R.string.feed_filter_custom), custom, onPickDates)
        }
    }

    CollapsibleSection(
        stringResource(R.string.feed_filter_tlp),
        tlpOpen,
        { tlpOpen = it },
        count = filters.tlp.size.takeIf { it > 0 },
        summary = filters.tlp.sorted().joinToString { TlpColors.label(it) }.ifEmpty { null },
    ) {
        Chips {
            TLP_CHOICES.forEach { tlp ->
                Choice(TlpColors.label(tlp), tlp in filters.tlp) { onFiltersChange(filters.copy(tlp = filters.tlp.toggle(tlp))) }
            }
        }
    }

    val confidenceNames = Confidence.entries.associateWith { confidenceName(it) }
    CollapsibleSection(
        stringResource(R.string.feed_filter_confidence),
        confidenceOpen,
        { confidenceOpen = it },
        count = filters.confidence.size.takeIf { it > 0 },
        summary = filters.confidence.sorted().joinToString { confidenceNames.getValue(it) }.ifEmpty { null },
    ) {
        Chips {
            Confidence.entries.forEach { level ->
                Choice(confidenceNames.getValue(level), level in filters.confidence) {
                    onFiltersChange(filters.copy(confidence = filters.confidence.toggle(level)))
                }
            }
        }
    }

    val picked = SHEET_FIELDS.flatMap { filters.entities[it] }
    CollapsibleSection(
        stringResource(R.string.feed_filter_entities),
        entitiesOpen,
        { entitiesOpen = it },
        count = picked.size.takeIf { it > 0 },
        summary = picked.joinToString().ifEmpty { null },
    ) {
        SHEET_FIELDS.forEach { field -> FieldRow(field, filters.entities[field]) { onOpenPicker(field) } }
    }
}

@Composable
private fun Chips(content: @Composable () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = DesignTokens.Spacing.screen),
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
    ) { content() }
}

@Composable
private fun Choice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) ({ Icon(Icons.Filled.Check, contentDescription = null, Modifier.size(DesignTokens.Size.iconInline)) }) else null,
    )
}

/** One entity field: its name, what is picked, and a tap to search for more. */
@Composable
private fun FieldRow(
    field: FilterField,
    selected: List<String>,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.feed_filter_choose), role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = DesignTokens.Spacing.screen, vertical = DesignTokens.Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m),
    ) {
        Column(Modifier.weight(1f)) {
            Text(fieldName(field), style = MaterialTheme.typography.bodyLarge)
            if (selected.isNotEmpty()) {
                Text(selected.joinToString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The shared type-ahead sheet over `filter-options`: type, the ViewModel looks up, tap to add or remove. */
@Composable
private fun EntityPickerSheet(
    field: FilterField,
    picker: PickerUi,
    filters: FeedFilters,
    onFiltersChange: (FeedFilters) -> Unit,
    onPicker: (PickerEvent) -> Unit,
) {
    val name = fieldName(field)
    SearchPickerSheet(
        title = name,
        query = picker.query,
        onQueryChange = { onPicker(PickerEvent.Query(it)) },
        searchPlaceholder = stringResource(R.string.feed_filter_search_hint, name),
        onDismiss = { onPicker(PickerEvent.Close) },
    ) {
        EntityOptions(
            field = field,
            state = picker.options,
            selected = filters.entities[field],
            onToggle = { value -> onFiltersChange(filters.copy(entities = filters.entities.with(field, filters.entities[field].toggle(value)))) },
            onRetry = { onPicker(PickerEvent.Retry) },
        )
    }
}

@Composable
internal fun EntityOptions(
    field: FilterField,
    state: PickerState,
    selected: List<String>,
    onToggle: (String) -> Unit,
    onRetry: () -> Unit,
) {
    when {
        state is PickerState.Failed -> {
            Text(state.error.userMessage(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = onRetry) { Text(stringResource(io.github.darkpandawarrior.threatwatch.core.designsystem.R.string.ds_retry)) }
        }
        // An answer for the field picked before this one is as good as none.
        state !is PickerState.Ready || state.field != field ->
            Box(Modifier.fillMaxWidth().padding(DesignTokens.Spacing.xxl), contentAlignment = Alignment.Center) { ExpressiveLoadingIndicator() }
        state.options.isEmpty() ->
            Text(
                stringResource(R.string.feed_filter_no_matches),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(DesignTokens.Spacing.l),
            )
        else ->
            LazyColumn {
                items(state.options, key = { it.value }) { option ->
                    val on = option.value in selected
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .toggleable(value = on, role = Role.Checkbox) { onToggle(option.value) }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = DesignTokens.Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(option.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        if (on) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateRangeDialog(
    current: PublishedRange,
    onPicked: (PublishedRange) -> Unit,
    onDismiss: () -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val between = current as? PublishedRange.Between
    val state =
        rememberDateRangePickerState(
            initialSelectedStartDateMillis = between?.from?.let { pickerMillis(it, zone) },
            initialSelectedEndDateMillis = between?.to?.let { pickerMillis(it, zone) },
        )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            val start = state.selectedStartDateMillis
            TextButton(
                enabled = start != null,
                onClick = { if (start != null) onPicked(dayRange(start, state.selectedEndDateMillis, zone)) },
            ) { Text(stringResource(R.string.feed_filter_dates_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feed_filter_dates_cancel)) } },
    ) {
        DateRangePicker(state = state, modifier = Modifier.weight(1f))
    }
}

/**
 * The date picker speaks in UTC midnights; the filter means whole days where the user is. Both ends are
 * inclusive, and one picked day means that day alone.
 */
internal fun dayRange(
    startMillis: Long,
    endMillis: Long?,
    zone: ZoneId,
): PublishedRange.Between {
    fun day(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
    val first = day(startMillis)
    val last = endMillis?.let(::day) ?: first
    return PublishedRange.Between(first.atStartOfDay(zone).toInstant(), last.plusDays(1).atStartOfDay(zone).toInstant().minusSeconds(1))
}

private fun pickerMillis(
    at: Instant,
    zone: ZoneId,
): Long = at.atZone(zone).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

/** "Last 7 days", "1 Dec 2026 to 5 Dec 2026", or null for any time. */
@Composable
private fun publishedLabel(range: PublishedRange): String? {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).withZone(ZoneId.systemDefault())
    return when (range) {
        PublishedRange.AnyTime -> null
        is PublishedRange.Within -> {
            val preset = PRESETS.firstOrNull { it.first == range }
            if (preset != null) stringResource(preset.second) else stringResource(R.string.feed_filter_last_days, range.duration.toDays())
        }
        is PublishedRange.Between -> {
            val from = range.from?.let(formatter::format)
            val to = range.to?.let(formatter::format)
            when {
                from != null && to != null -> if (from == to) from else stringResource(R.string.feed_filter_between, from, to)
                from != null -> stringResource(R.string.feed_filter_since, from)
                to != null -> stringResource(R.string.feed_filter_until, to)
                else -> null
            }
        }
    }
}

@Composable
private fun confidenceName(level: Confidence): String =
    stringResource(
        when (level) {
            Confidence.High -> R.string.feed_filter_confidence_high
            Confidence.Medium -> R.string.feed_filter_confidence_medium
            Confidence.Low -> R.string.feed_filter_confidence_low
        },
    )

@Composable
private fun fieldName(field: FilterField): String =
    stringResource(
        when (field) {
            FilterField.Categories -> R.string.feed_field_categories
            FilterField.Actors -> R.string.feed_field_actors
            FilterField.RansomwareFamilies -> R.string.feed_field_families
            FilterField.Products -> R.string.feed_field_products
            FilterField.Vendors -> R.string.feed_field_vendors
            FilterField.Tools -> R.string.feed_field_tools
            FilterField.Techniques -> R.string.feed_field_techniques
            FilterField.TargetSectors -> R.string.feed_field_sectors
            FilterField.TargetCountries -> R.string.feed_field_countries
        },
    )

/** The chips for the filters that are on, each with the filters that are left once it is removed. */
@Composable
internal fun activeFilters(
    filters: FeedFilters,
    labels: Map<String, String> = emptyMap(),
): List<Pair<ActiveFilter, FeedFilters>> {
    val on = mutableListOf<Pair<ActiveFilter, FeedFilters>>()
    filters.ransomware?.let { only ->
        val label = stringResource(if (only) R.string.feed_filter_ransomware else R.string.feed_filter_no_ransomware)
        on += ActiveFilter("ransomware", label) to filters.copy(ransomware = null)
    }
    publishedLabel(filters.published)?.let { on += ActiveFilter("published", it) to filters.copy(published = PublishedRange.AnyTime) }
    filters.tlp.sorted().filter { it != Tlp.Unknown }.forEach { tlp ->
        on += ActiveFilter("tlp:$tlp", TlpColors.label(tlp)) to filters.copy(tlp = filters.tlp - tlp)
    }
    filters.confidence.sorted().forEach { level ->
        val label = stringResource(R.string.feed_filter_confidence_chip, confidenceName(level))
        on += ActiveFilter("confidence:$level", label) to filters.copy(confidence = filters.confidence - level)
    }
    FilterField.entries.forEach { field ->
        filters.entities[field].forEach { value ->
            // Categories are held as section keys, so they are called by the section's name.
            val name = if (field == FilterField.Categories) labels[value] ?: value else value
            val label = stringResource(R.string.feed_filter_field_chip, fieldName(field), name)
            on += ActiveFilter("$field:$value", label) to filters.copy(entities = filters.entities.with(field, filters.entities[field] - value))
        }
    }
    filters.cves.forEach { cve -> on += ActiveFilter("cve:$cve", cve) to filters.copy(cves = filters.cves - cve) }
    return on
}

private fun <T> Set<T>.toggle(value: T): Set<T> = if (value in this) this - value else this + value

private fun List<String>.toggle(value: String): List<String> = if (value in this) this - value else this + value
