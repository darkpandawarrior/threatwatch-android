package io.github.darkpandawarrior.threatwatch.core.designsystem.state

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.R
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.EmptyState
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ErrorState
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.ExpressiveLoadingIndicator
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.MotionTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.OfflineUmbrella
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThreatColors

/**
 * What a data screen is showing. Ported from kmp-toolkit's `ScreenState` and Doori's `ScreenStateContent`,
 * trimmed to the five cases this app has: loading, empty, offline, error, content (optionally stale or
 * partly failed).
 */
@Immutable
sealed interface ScreenState<out T> {
    data object Loading : ScreenState<Nothing>

    data object Empty : ScreenState<Nothing>

    data object NoNetwork : ScreenState<Nothing>

    data class Error(val message: String) : ScreenState<Nothing>

    /**
     * [isStale]: cached data is on screen while a refresh runs (a thin progress bar, never a blank screen).
     * [partialError]: some data loaded and some did not (an inline banner over what did load).
     * [offlineNotice]: what is shown is a saved copy because the server cannot be reached (a banner that
     * slides in and out; it replaces [partialError] when both would apply).
     */
    data class Content<T>(
        val data: T,
        val isStale: Boolean = false,
        val partialError: String? = null,
        val offlineNotice: String? = null,
    ) : ScreenState<T>
}

/**
 * The shared host for a data screen: skeleton while loading, an empty state with a call to action,
 * an offline or error state with retry, and the content, cross-fading between them. The cross-fade is
 * keyed on the state KIND, so new data inside [ScreenState.Content] updates in place without re-animating.
 */
@Composable
fun <T> ScreenStateContent(
    state: ScreenState<T>,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    loading: @Composable () -> Unit = { DefaultLoadingState() },
    empty: @Composable () -> Unit = { EmptyState(title = stringResource(R.string.ds_empty_default)) },
    error: @Composable (String) -> Unit = { ErrorState(message = it, onRetry = onRetry) },
    content: @Composable (T) -> Unit,
) {
    val latest by rememberUpdatedState(state)
    val reduced = LocalReducedMotion.current
    AnimatedContent(
        targetState = state,
        modifier = modifier,
        contentKey = { it::class },
        transitionSpec = {
            if (reduced) {
                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            } else {
                fadeIn(tween(MotionTokens.Duration.MEDIUM2)) togetherWith fadeOut(tween(MotionTokens.Duration.SHORT3))
            }
        },
        label = "screenState",
    ) { target ->
        // An exiting kind must render its own snapshot; the same kind should render the freshest data.
        val shown = if (target::class == latest::class) latest else target
        when (shown) {
            ScreenState.Loading -> loading()
            ScreenState.Empty -> empty()
            ScreenState.NoNetwork ->
                ErrorState(
                    message = stringResource(R.string.ds_offline_message),
                    title = stringResource(R.string.ds_offline_title),
                    onRetry = onRetry,
                )
            is ScreenState.Error -> error(shown.message)
            is ScreenState.Content ->
                Column(Modifier.fillMaxSize()) {
                    if (shown.isStale) {
                        LinearProgressIndicator(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite })
                    }
                    OfflineNoticeBanner(shown.offlineNotice, onRetry)
                    shown.partialError?.let { PartialErrorBanner(it, onRetry) }
                    Box(Modifier.weight(1f)) { content(shown.data) }
                }
        }
    }
}

@Composable
fun DefaultLoadingState(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ExpressiveLoadingIndicator() }
}

/** Inline retry banner for [ScreenState.Content.partialError]: sits above the loaded content. */
@Composable
fun PartialErrorBanner(
    message: String,
    onRetry: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    // As in the offline banner: at large font sizes the button sits under the text instead of squeezing it.
    val stacked = LocalDensity.current.fontScale > STACK_FONT_SCALE
    val retry: @Composable () -> Unit = {
        if (onRetry != null) TextButton(onClick = onRetry) { Text(stringResource(R.string.ds_retry), style = MaterialTheme.typography.labelMedium) }
    }
    Column(
        modifier
            .fillMaxWidth()
            .background(ThreatColors.warning.copy(alpha = 0.14f))
            .padding(horizontal = DesignTokens.Spacing.l, vertical = DesignTokens.Spacing.s)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = ThreatColors.warning, modifier = Modifier.size(DesignTokens.Size.iconInline))
            Spacer(Modifier.width(DesignTokens.Spacing.s))
            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            if (!stacked) retry()
        }
        if (stacked) Box(Modifier.align(Alignment.End)) { retry() }
    }
}

/**
 * "You are looking at a saved copy": slides in when [message] appears and out when it goes null, keeping the
 * last text on screen while it collapses. Polite live region, so TalkBack announces it once without
 * stealing focus. Instant under reduced motion.
 */
private const val STACK_FONT_SCALE = 1.3f

@Composable
fun OfflineNoticeBanner(
    message: String?,
    onRetry: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var lastMessage by remember { mutableStateOf(message.orEmpty()) }
    if (message != null && message != lastMessage) lastMessage = message
    val reduced = LocalReducedMotion.current
    val duration = if (reduced) 0 else MotionTokens.Duration.MEDIUM2
    AnimatedVisibility(
        visible = message != null,
        modifier = modifier,
        enter = expandVertically(tween(duration)) + fadeIn(tween(duration)),
        exit = shrinkVertically(tween(duration)) + fadeOut(tween(duration)),
    ) {
        // The button sits under the text at large font sizes: beside it, the message was squeezed into a five line column.
        val stacked = LocalDensity.current.fontScale > STACK_FONT_SCALE
        val body: @Composable (Modifier) -> Unit = { m ->
            Text(lastMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, modifier = m)
        }
        val retry: @Composable () -> Unit = {
            if (onRetry != null) TextButton(onClick = onRetry) { Text(stringResource(R.string.ds_retry), style = MaterialTheme.typography.labelMedium) }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(ThreatColors.warning.copy(alpha = 0.14f))
                .padding(horizontal = DesignTokens.Spacing.l, vertical = DesignTokens.Spacing.s)
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // The umbrella mini owns the mini slot while offline (it outranks the shield and the patrol strip).
                OfflineUmbrella(compact = true, description = null)
                Spacer(Modifier.width(DesignTokens.Spacing.s))
                body(Modifier.weight(1f))
                if (!stacked) retry()
            }
            if (stacked) Box(Modifier.align(Alignment.End)) { retry() }
        }
    }
}
