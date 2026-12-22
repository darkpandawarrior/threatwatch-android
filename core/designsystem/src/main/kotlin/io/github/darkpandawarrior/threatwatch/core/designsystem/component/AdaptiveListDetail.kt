package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch

/**
 * The canonical list-detail layout: a list and the item it opened side by side when the window is wide, one at a
 * time when it is not. The caller supplies the panes and this decides which are visible, so a phone keeps the plain
 * one-screen-at-a-time flow its own navigation already gives it and only a wide window uses this at all.
 *
 * [list] gets a callback that selects an item by its string key; [detail] shows the selected item and a way back
 * (a single-pane window returns to the list, a two-pane one clears the selection); [placeholder] fills the detail
 * pane while nothing is selected. Back is predictive, handled by the scaffold navigator.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun AdaptiveListDetail(
    list: @Composable (onSelect: (String) -> Unit) -> Unit,
    detail: @Composable (key: String, onBack: () -> Unit) -> Unit,
    placeholder: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val navigator = rememberListDetailPaneScaffoldNavigator<String>()
    val scope = rememberCoroutineScope()
    val twoPanes = navigator.scaffoldDirective.maxHorizontalPartitions > 1
    NavigableListDetailPaneScaffold(
        navigator = navigator,
        // Back closes the story and leaves the list. The default pops until the visible panes change, which with both
        // panes showing means leaving the screen.
        defaultBackBehavior = BackNavigationBehavior.PopUntilContentChange,
        modifier = modifier,
        // The panes are plain, not AnimatedPane: inside the app's shared-transition host that drew garbage on a tablet window.
        // AnimatedPane is also what drops the hidden pane in a one-pane window, so that is done here by hand.
        listPane = {
            val selected = navigator.currentDestination?.contentKey
            if (twoPanes || selected == null) {
                list { key -> scope.launch { navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, key) } }
            }
        },
        detailPane = {
            val selected = navigator.currentDestination?.contentKey
            if (selected != null) {
                key(selected) { detail(selected) { scope.launch { navigator.navigateBack() } } }
            } else if (twoPanes) {
                placeholder()
            }
        },
    )
}

/** Width at which the window counts as expanded (Material window size classes): tablets, unfolded foldables, desktop windows. */
const val EXPANDED_WIDTH_DP = 840

/** True when the window is at least [EXPANDED_WIDTH_DP] wide. Follows rotation, folding and desktop resizing. */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun rememberIsExpandedWidth(): Boolean =
    androidx.compose.material3.adaptive.currentWindowAdaptiveInfo().windowSizeClass.isWidthAtLeastBreakpoint(EXPANDED_WIDTH_DP)
