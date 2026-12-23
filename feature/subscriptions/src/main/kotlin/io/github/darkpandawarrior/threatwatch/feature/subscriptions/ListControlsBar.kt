package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ChipOption
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionChipRow

/**
 * The filter chips with their counts and the order menu. While [complete] is false not every page is in, and a
 * line under the chips says how much the counts and the order cover.
 */
@Composable
internal fun ListControlsBar(
    controls: ListControls,
    counts: Map<SubscriptionFilter, Int>,
    loadedCount: Int,
    complete: Boolean,
    failed: Boolean,
    onFilter: (SubscriptionFilter) -> Unit,
    onOrder: (SubscriptionOrder) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().padding(top = DesignTokens.Spacing.xs)) {
        SectionChipRow(
            options =
                SubscriptionFilter.entries.map {
                    ChipOption(it.name, stringResource(R.string.subs_filter_chip, stringResource(it.label), counts[it] ?: 0))
                },
            selectedKey = controls.filter.name,
            onSelect = { key -> key?.let { onFilter(SubscriptionFilter.valueOf(it)) } },
        )
        OrderMenu(controls.order, onOrder, Modifier.padding(horizontal = DesignTokens.Spacing.s))
        if (!complete) {
            Text(
                stringResource(if (failed) R.string.subs_partial_failed else R.string.subs_partial_loading, loadedCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = DesignTokens.Spacing.screen),
            )
        }
    }
}

@Composable
private fun OrderMenu(
    order: SubscriptionOrder,
    onOrder: (SubscriptionOrder) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        TextButton(onClick = { open = true }) {
            Text(stringResource(R.string.subs_order_button, stringResource(order.label)))
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            SubscriptionOrder.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.label)) },
                    onClick = {
                        open = false
                        onOrder(option)
                    },
                    trailingIcon = if (option == order) ({ Icon(Icons.Filled.Check, contentDescription = null) }) else null,
                    modifier = Modifier.semantics { selected = option == order },
                )
            }
        }
    }
}

/** What a filter with nothing in it says, with the way back. */
@Composable
internal fun NoMatch(
    filter: SubscriptionFilter,
    onShowAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().padding(DesignTokens.Spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val message =
            when (filter) {
                SubscriptionFilter.All -> R.string.subs_empty_title
                SubscriptionFilter.Active -> R.string.subs_none_active
                SubscriptionFilter.Paused -> R.string.subs_none_paused
                SubscriptionFilter.DueSoon -> R.string.subs_none_due_soon
            }
        Text(stringResource(message), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (filter != SubscriptionFilter.All) TextButton(onClick = onShowAll) { Text(stringResource(R.string.subs_show_all)) }
    }
}

private val SubscriptionFilter.label: Int
    get() =
        when (this) {
            SubscriptionFilter.All -> R.string.subs_filter_all
            SubscriptionFilter.Active -> R.string.subs_state_active
            SubscriptionFilter.Paused -> R.string.subs_state_paused
            SubscriptionFilter.DueSoon -> R.string.subs_filter_due_soon
        }

private val SubscriptionOrder.label: Int
    get() =
        when (this) {
            SubscriptionOrder.Newest -> R.string.subs_order_newest
            SubscriptionOrder.Oldest -> R.string.subs_order_oldest
            SubscriptionOrder.NextFire -> R.string.subs_order_next_fire
            SubscriptionOrder.Name -> R.string.subs_order_name
        }
