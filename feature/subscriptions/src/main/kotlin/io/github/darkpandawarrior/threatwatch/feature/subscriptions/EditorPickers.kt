package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SearchPickerSheet
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.ExpressiveLoadingIndicator
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.motionEffectsSpring
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.motionSpatialSpring
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.userMessage
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.FilterOption
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant

/** The values already chosen for one field, each a chip that pops in and carries its own remove button. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectedValueChips(
    field: FilterField,
    draft: EditorDraft,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val values = draft.selected(field)
    if (values.isEmpty()) return
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s), verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
        values.forEach { value ->
            key(field, value) {
                PopIn {
                    val label = draft.labelOf(field, value)
                    val remove = stringResource(R.string.subs_remove_value, label)
                    InputChip(
                        selected = true,
                        onClick = { onRemove(value) },
                        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingIcon = { Icon(Icons.Filled.Close, contentDescription = remove, modifier = Modifier.size(DesignTokens.Size.iconInline)) },
                    )
                }
            }
        }
    }
}

/** Springs in the first time it is composed (a freshly chosen value), instant under reduced motion. */
@Composable
private fun PopIn(content: @Composable () -> Unit) {
    val reduced = LocalReducedMotion.current
    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = visible,
        enter = scaleIn(motionSpatialSpring(reduced), initialScale = 0.6f) + fadeIn(motionEffectsSpring(reduced)),
    ) { content() }
}

/**
 * Categories are few, so they are shown as chips right in the form instead of behind a search. A chosen value is
 * drawn, and can be removed, while the options load, when they fail and when they leave it out.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryChips(
    options: StateFlow<OptionsState>,
    selected: List<String>,
    onToggle: (FilterOption) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    labelOf: (String) -> String = { it },
) {
    val state by options.collectAsStateWithLifecycle()
    val offered = (state as? OptionsState.Ready)?.options.orEmpty()
    val unlisted = selected.filter { value -> offered.none { it.value == value } }.map { FilterOption(it, labelOf(it)) }
    Column(modifier) {
        when (val s = state) {
            OptionsState.Loading -> Box(Modifier.fillMaxWidth().padding(DesignTokens.Spacing.m), contentAlignment = Alignment.Center) { ExpressiveLoadingIndicator() }
            is OptionsState.Failed -> InlineRetry(s.error.userMessage(), onRetry)
            is OptionsState.Ready -> Unit
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
            (offered + unlisted).forEach { option ->
                val isSelected = option.value in selected
                FilterChip(
                    selected = isSelected,
                    onClick = { onToggle(option) },
                    label = { Text(option.label) },
                    leadingIcon = if (isSelected) ({ Icon(Icons.Filled.Check, null, Modifier.size(DesignTokens.Size.iconInline)) }) else null,
                )
            }
        }
    }
}

@Composable
private fun InlineRetry(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
        TextButton(onClick = onRetry) { Text(stringResource(R.string.subs_retry)) }
    }
}

/** The search sheet for one filter field: type, the ViewModel looks up (debounced), tap to add or remove. */
@Composable
fun FilterPickerSheet(
    field: FilterField,
    query: StateFlow<String>,
    options: StateFlow<OptionsState>,
    selected: List<String>,
    onQueryChange: (String) -> Unit,
    onToggle: (FilterOption) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val text by query.collectAsStateWithLifecycle()
    val state by options.collectAsStateWithLifecycle()
    SearchPickerSheet(
        title = field.label(),
        query = text,
        onQueryChange = onQueryChange,
        searchPlaceholder = stringResource(R.string.subs_filter_search_hint, field.label().lowercase()),
        onDismiss = onDismiss,
    ) {
        when (val s = state) {
            OptionsState.Loading -> Box(Modifier.fillMaxWidth().padding(DesignTokens.Spacing.xxl), contentAlignment = Alignment.Center) { ExpressiveLoadingIndicator() }
            is OptionsState.Failed -> InlineRetry(s.error.userMessage(), onRetry)
            is OptionsState.Ready ->
                if (s.options.isEmpty()) {
                    Text(
                        stringResource(R.string.subs_filter_no_matches),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(DesignTokens.Spacing.l),
                    )
                } else {
                    LazyColumn {
                        items(s.options, key = { it.value }) { option ->
                            OptionRow(option.label, option.value in selected) { onToggle(option) }
                        }
                    }
                }
        }
    }
}

@Composable
private fun OptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics {
                role = Role.Checkbox
                this.selected = selected
            }.clickable(onClick = onClick)
            .padding(horizontal = DesignTokens.Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
}

/** The timezone search sheet: region cities plus UTC, with today's UTC offset next to each. */
@Composable
fun TimezonePickerSheet(
    selectedId: String,
    now: Instant,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val all = remember(now.epochSecond / SECONDS_PER_DAY) { TimezoneCatalog.all(now) }
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(query, all) { TimezoneCatalog.search(all, query) }
    SearchPickerSheet(
        title = stringResource(R.string.subs_timezone),
        query = query,
        onQueryChange = { query = it },
        searchPlaceholder = stringResource(R.string.subs_timezone_search_hint),
        onDismiss = onDismiss,
    ) {
        if (shown.isEmpty()) {
            Text(stringResource(R.string.subs_filter_no_matches), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(DesignTokens.Spacing.l))
        } else {
            LazyColumn {
                items(shown, key = { it.id }) { zone ->
                    val isSelected = zone.id == selectedId
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .semantics {
                                role = Role.RadioButton
                                this.selected = isSelected
                            }.clickable { onSelect(zone.id) }
                            .padding(horizontal = DesignTokens.Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(zone.display, style = MaterialTheme.typography.bodyLarge)
                            Text(zone.offset, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (isSelected) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

private const val SECONDS_PER_DAY = 86_400L
