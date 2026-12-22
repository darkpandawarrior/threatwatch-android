package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.R

private const val BADGE_FONT_SCALE = 1.3f

/** The icon that opens a filter sheet, badged with how many filters are on. TalkBack hears the count with the name. */
@Composable
fun FilterButton(
    activeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description =
        if (activeCount > 0) {
            pluralStringResource(R.plurals.ds_filters_active, activeCount, activeCount)
        } else {
            stringResource(R.string.ds_filters)
        }
    // The badge sits over the button, not inside it: IconButton clips to a circle and would cut a large digit.
    Box(modifier) {
        IconButton(onClick = onClick) {
            Icon(painterResource(R.drawable.ds_ic_filter), contentDescription = description)
        }
        if (activeCount > 0) {
            // Silent: the icon's description already says the number. Its text stops growing early, or at large
            // font sizes the badge sat on top of the icon it counts for.
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, minOf(density.fontScale, BADGE_FONT_SCALE))) {
                Badge(Modifier.align(Alignment.TopEnd).clearAndSetSemantics {}) { Text(activeCount.toString()) }
            }
        }
    }
}

/**
 * The filter bottom sheet: a title, a scrolling body, and a footer that stays put with "Clear all" and the
 * apply button. Put the result in [applyLabel] ("Show 12 stories"). Stateless: show it while the caller's flag
 * is set, and clear the flag in [onDismiss] and [onApply].
 *
 * [content] is already inside a vertical scroll, so do not nest a `LazyColumn` in it. It gets no side padding:
 * pad it with [DesignTokens.Spacing.screen], which [CollapsibleSection] headers already do.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSheetScaffold(
    title: String,
    onDismiss: () -> Unit,
    onClearAll: () -> Unit,
    onApply: () -> Unit,
    modifier: Modifier = Modifier,
    applyLabel: String = stringResource(R.string.ds_filter_apply),
    clearEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        FilterSheetContent(title, onClearAll, onApply, Modifier.navigationBarsPadding(), applyLabel, clearEnabled, content)
    }
}

/** The inside of [FilterSheetScaffold], apart from its window so it can be previewed and screenshot. */
@Composable
fun FilterSheetContent(
    title: String,
    onClearAll: () -> Unit,
    onApply: () -> Unit,
    modifier: Modifier = Modifier,
    applyLabel: String = stringResource(R.string.ds_filter_apply),
    clearEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val gutter = Modifier.fillMaxWidth().padding(horizontal = DesignTokens.Spacing.screen)
    Column(modifier.fillMaxWidth().padding(bottom = DesignTokens.Spacing.l)) {
        Text(
            title,
            gutter.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        // fill = false: a short sheet stays short, a long one scrolls above the footer.
        Column(
            Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = DesignTokens.Spacing.m),
            content = content,
        )
        // Wraps at large font sizes instead of squeezing either button.
        FlowRow(gutter, horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onClearAll, enabled = clearEnabled) { Text(stringResource(R.string.ds_filter_clear_all)) }
            Button(onClick = onApply) { Text(applyLabel) }
        }
    }
}
