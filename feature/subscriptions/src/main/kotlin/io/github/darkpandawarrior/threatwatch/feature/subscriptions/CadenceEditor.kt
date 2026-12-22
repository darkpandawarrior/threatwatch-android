/*
 * Copyright 2024 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

// Adapted from androidx-material3-samples/.../samples/ButtonGroupSamples.kt (`SingleSelectConnectedButtonGroupSample`)
// and ListSamples.kt (expand in place), changes: two fixed rows of connected ToggleButtons instead of one FlowRow,
// weekday row, per-kind inputs revealed with the theme's fast spatial spring (cut under reduced motion).

package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.model.CadenceKind
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionDraft
import kotlin.math.roundToInt
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

private const val LARGE_TEXT = 1.3f

/** What the cadence editor reports. Each is one ViewModel call, so the screen holds no cadence state of its own. */
class CadenceActions(
    val onKind: (CadenceKind) -> Unit,
    val onMinute: (Int) -> Unit,
    val onTime: (LocalTime) -> Unit,
    val onDay: (DayOfWeek) -> Unit,
    val onDayOfMonth: (Int) -> Unit,
    val onMonth: (Month) -> Unit,
)

/**
 * The cadence form: six kinds as connected rows of toggle buttons (the selection morphs the button shape),
 * and under them only the inputs the chosen kind has, which expand and collapse in place.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CadenceEditor(
    draft: SubscriptionDraft,
    actions: CadenceActions,
    modifier: Modifier = Modifier,
) {
    val kind = draft.cadenceKind
    Column(modifier, verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m)) {
        // Two to a row at large text, so no name is cut off.
        val perRow = if (LocalDensity.current.fontScale > LARGE_TEXT) 2 else 3
        CadenceKind.entries.chunked(perRow).forEach { KindRow(it, kind, actions.onKind) }

        Reveal(kind == CadenceKind.Realtime) {
            Text(stringResource(R.string.subs_cadence_realtime_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Reveal(kind == CadenceKind.Hourly) { MinuteField(draft.minute ?: 0, actions.onMinute) }
        Reveal(kind in setOf(CadenceKind.Daily, CadenceKind.Weekly, CadenceKind.Monthly, CadenceKind.Yearly)) {
            TimeField(draft.time, actions.onTime)
        }
        Reveal(kind == CadenceKind.Weekly) { DayOfWeekRow(draft.dayOfWeek, actions.onDay) }
        Reveal(kind == CadenceKind.Yearly) { MonthChips(draft.month, actions.onMonth) }
        Reveal(kind == CadenceKind.Monthly || kind == CadenceKind.Yearly) {
            Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
                Text(stringResource(R.string.subs_cadence_day_of_month), style = MaterialTheme.typography.labelLarge)
                DayOfMonthGrid(draft.dayOfMonth, actions.onDayOfMonth)
                Text(stringResource(R.string.subs_cadence_day_cap_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Expands in place with the theme's fast spatial spring; cut under reduced motion. */
@Composable
private fun Reveal(
    visible: Boolean,
    content: @Composable () -> Unit,
) {
    val reduced = LocalReducedMotion.current
    val spatial = if (reduced) snap() else MaterialTheme.motionScheme.fastSpatialSpec<IntSize>()
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(spatial) + fadeIn(),
        exit = shrinkVertically(spatial) + fadeOut(),
    ) { content() }
}

@Composable
private fun KindRow(
    kinds: List<CadenceKind>,
    selected: CadenceKind,
    onSelect: (CadenceKind) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        kinds.forEachIndexed { index, kind ->
            ToggleButton(
                checked = kind == selected,
                onCheckedChange = { if (it) onSelect(kind) },
                shapes =
                    when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        kinds.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { role = Role.RadioButton },
            ) {
                Text(kind.label(), maxLines = 1)
            }
        }
    }
}

@Composable
private fun CadenceKind.label(): String =
    stringResource(
        when (this) {
            CadenceKind.Realtime -> R.string.subs_kind_realtime
            CadenceKind.Hourly -> R.string.subs_kind_hourly
            CadenceKind.Daily -> R.string.subs_kind_daily
            CadenceKind.Weekly -> R.string.subs_kind_weekly
            CadenceKind.Monthly -> R.string.subs_kind_monthly
            CadenceKind.Yearly -> R.string.subs_kind_yearly
        },
    )

@Composable
private fun MinuteField(
    minute: Int,
    onMinute: (Int) -> Unit,
) {
    val description = stringResource(R.string.subs_cadence_minute_description, minute)
    Column {
        Text(stringResource(R.string.subs_cadence_minute, minute), style = MaterialTheme.typography.labelLarge)
        Slider(
            value = minute.toFloat(),
            // Rounded: a snapped step can arrive a hair under its number (30.999998 for 31), and truncating loses it.
            onValueChange = { onMinute(it.roundToInt().coerceIn(0, 59)) },
            valueRange = 0f..59f,
            steps = 58,
            modifier = Modifier.semantics { contentDescription = description },
        )
    }
}

/** A button showing the time ("09:00"); tapping opens the Material time picker in a dialog (24-hour). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeField(
    time: LocalTime?,
    onTime: (LocalTime) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val shown = time?.format(EditorDraft.TIME_FORMAT) ?: "--:--"
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m)) {
        Text(stringResource(R.string.subs_cadence_time), style = MaterialTheme.typography.labelLarge)
        OutlinedButton(onClick = { open = true }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(shown, style = MaterialTheme.typography.titleMedium)
        }
    }
    if (open) {
        val state = rememberTimePickerState(initialHour = time?.hour ?: 9, initialMinute = time?.minute ?: 0, is24Hour = true)
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        onTime(LocalTime.of(state.hour, state.minute))
                        open = false
                    },
                ) { Text(stringResource(R.string.subs_ok)) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.subs_cancel)) } },
            title = { Text(stringResource(R.string.subs_cadence_time)) },
            text = { TimePicker(state) },
        )
    }
}

@Composable
private fun DayOfWeekRow(
    selected: DayOfWeek?,
    onDay: (DayOfWeek) -> Unit,
) {
    val days = DayOfWeek.entries
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        days.forEachIndexed { index, day ->
            val full = day.getDisplayName(TextStyle.FULL, Locale.getDefault())
            ToggleButton(
                checked = day == selected,
                onCheckedChange = { if (it) onDay(day) },
                shapes =
                    when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        days.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                    role = Role.RadioButton
                    contentDescription = full
                },
                contentPadding = PaddingValues(0.dp),
            ) {
                Text(day.getDisplayName(TextStyle.NARROW, Locale.getDefault()), maxLines = 1)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthChips(
    selected: Month?,
    onMonth: (Month) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
        Text(stringResource(R.string.subs_cadence_month), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
            Month.entries.forEach { month ->
                FilterChip(
                    selected = month == selected,
                    onClick = { onMonth(month) },
                    label = { Text(month.getDisplayName(TextStyle.SHORT, Locale.getDefault())) },
                )
            }
        }
    }
}

/** Days 1 to 28 as a seven-column grid: 28 is the most the server accepts (every month has it). */
@Composable
private fun DayOfMonthGrid(
    selected: Int?,
    onDay: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
        (1..28).chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                week.forEach { day ->
                    val isSelected = day == selected
                    Surface(
                        selected = isSelected,
                        onClick = { onDay(day) },
                        shape = CircleShape,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(DAY_CELL).semantics { role = Role.RadioButton },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(day.toString(), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

private val DAY_CELL = 44.dp
