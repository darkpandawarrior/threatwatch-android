@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.github.darkpandawarrior.threatwatch.core.designsystem.motion

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/*
 * The ONE file that touches `@ExperimentalMaterial3ExpressiveApi` (material3 1.5.0 still marks
 * LoadingIndicator experimental). If a later release renames or stabilises it, this is the only edit.
 */

/** Shape-morphing loading indicator (M3 Expressive). A functional progress cue, so it is exempt from reduced motion. */
@Composable
fun ExpressiveLoadingIndicator(modifier: Modifier = Modifier) {
    LoadingIndicator(modifier = modifier)
}

/** The Expressive indicator for `PullToRefreshBox(indicator = ...)`: morphs while you pull, spins while refreshing. */
@Composable
fun ExpressivePullToRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    PullToRefreshDefaults.LoadingIndicator(state = state, isRefreshing = isRefreshing, modifier = modifier)
}
