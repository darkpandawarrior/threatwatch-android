package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.EmptyState
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpIconButton
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpItem
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SkeletonBlock
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.ExpressiveLoadingIndicator
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.ExpressivePullToRefreshIndicator
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.SharedScopes
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.containerBounds
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.staggeredEnter
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.GuardAsleep
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.LocalSessionRefreshing
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.LocalFullSceneBusy
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.OnboardSubscribe
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.SentinelPatrol
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.SweepToBin
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.ScreenState
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.ScreenStateContent
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.isOffline
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.userMessage
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.model.toDataError
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant

/** Shared-bounds key of the FAB that grows into the editor. */
const val EDITOR_CONTAINER_KEY = "subscription_editor"

/** Hilt entry point of the list. [onOpen] shows the detail, [onCreate] the empty editor. */
@Composable
fun SubscriptionsDestination(
    onOpen: (String) -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
    scopes: SharedScopes? = null,
    viewModel: SubscriptionsViewModel = hiltViewModel(),
) {
    val items = viewModel.subscriptions.collectAsLazyPagingItems()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val pauseStates by viewModel.pauseStates.collectAsStateWithLifecycle()
    val now by viewModel.now.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    // The undo snackbar is a function of the ViewModel's window: it appears with it and is dismissed (the effect is
    // cancelled when `pending` changes or goes null) when the ViewModel closes it. No timer lives in the UI.
    LaunchedEffect(ui.pending?.id) {
        val pending = ui.pending ?: return@LaunchedEffect
        val result =
            snackbar.showSnackbar(
                DeleteVisuals(context.getString(R.string.subs_deleted, pending.name), context.getString(R.string.subs_undo)),
            )
        if (result == SnackbarResult.ActionPerformed) viewModel.onUndo()
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            // Launched, so a snackbar waiting for its turn does not hold up the next event.
            scope.launch {
                when (event) {
                    is SubscriptionsEvent.PauseFailed -> {
                        haptic.performHapticFeedback(HapticFeedbackType.Reject)
                        val message =
                            context.getString(
                                if (event.wantedPaused) R.string.subs_pause_failed else R.string.subs_resume_failed,
                                event.name,
                            )
                        val result = snackbar.showSnackbar(message, context.getString(R.string.subs_retry), duration = SnackbarDuration.Long)
                        if (result == SnackbarResult.ActionPerformed) viewModel.onTogglePause(event.id, event.wantedPaused)
                    }
                    is SubscriptionsEvent.DeleteFailed -> {
                        haptic.performHapticFeedback(HapticFeedbackType.Reject)
                        snackbar.showSnackbar(context.getString(R.string.subs_delete_failed, event.name), duration = SnackbarDuration.Long)
                    }
                }
            }
        }
    }

    SubscriptionsScreen(
        items = items,
        pauseStates = pauseStates,
        shakes = ui.shakes,
        now = now,
        snackbar = snackbar,
        onOpen = onOpen,
        onCreate = onCreate,
        onPausedChange = viewModel::onTogglePause,
        onDelete = viewModel::onDelete,
        modifier = modifier,
        scopes = scopes,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionsScreen(
    items: LazyPagingItems<Subscription>,
    pauseStates: Map<String, PauseUiState>,
    shakes: Map<String, Int>,
    now: Instant,
    snackbar: SnackbarHostState,
    onOpen: (String) -> Unit,
    onCreate: () -> Unit,
    onPausedChange: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier,
    scopes: SharedScopes? = null,
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.subs_title), modifier = Modifier.semantics { heading() }) },
                actions = {
                    HelpIconButton(
                        title = stringResource(R.string.subs_help_title),
                        items =
                            listOf(
                                HelpItem(stringResource(R.string.subs_help_what_heading), stringResource(R.string.subs_help_what_body)),
                                HelpItem(stringResource(R.string.subs_help_pause_heading), stringResource(R.string.subs_help_pause_body)),
                                HelpItem(stringResource(R.string.subs_help_delete_heading), stringResource(R.string.subs_help_delete_body)),
                            ),
                    )
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onCreate,
                modifier = Modifier.containerBounds(EDITOR_CONTAINER_KEY, scopes),
            ) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.subs_create))
            }
        },
        snackbarHost = { SubscriptionsSnackbarHost(snackbar) },
    ) { inner ->
        SubscriptionsBody(
            items = items,
            pauseStates = pauseStates,
            shakes = shakes,
            now = now,
            onOpen = onOpen,
            onCreate = onCreate,
            onPausedChange = onPausedChange,
            onDelete = onDelete,
            modifier = Modifier.padding(inner),
        )
    }
}

/** Pull-to-refresh around the state-switched list (the same pull logic as the feed). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubscriptionsBody(
    items: LazyPagingItems<Subscription>,
    pauseStates: Map<String, PauseUiState>,
    shakes: Map<String, Int>,
    now: Instant,
    onOpen: (String) -> Unit,
    onCreate: () -> Unit,
    onPausedChange: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier,
) {
    val pullState = rememberPullToRefreshState()
    var pulling by remember { mutableStateOf(false) }
    var transient by remember { mutableStateOf<TransientMini?>(null) }
    var transientSeq by remember { mutableIntStateOf(0) }
    LaunchedEffect(transient) {
        if (transient != null) {
            delay(TRANSIENT_MINI_MS)
            transient = null
        }
    }
    // The mini slot is shared: a session refresh (the shield) outranks a row's pause sketch.
    val miniFree = !LocalSessionRefreshing.current
    val scenes = !LocalFullSceneBusy.current
    LaunchedEffect(pulling) {
        if (pulling) {
            withTimeoutOrNull(PULL_TIMEOUT_MS) {
                snapshotFlow { items.loadState.refresh }.dropWhile { it !is LoadState.Loading }.first { it !is LoadState.Loading }
            }
            pulling = false
        }
    }
    PullToRefreshBox(
        isRefreshing = pulling,
        onRefresh = {
            pulling = true
            items.refresh()
        },
        modifier = modifier,
        state = pullState,
        indicator = { ExpressivePullToRefreshIndicator(pullState, pulling, Modifier.align(Alignment.TopCenter)) },
    ) {
        val refresh = items.loadState.refresh
        val refreshError = (refresh as? LoadState.Error)?.error?.toDataError()
        val refreshErrorText = refreshError?.userMessage()
        val state: ScreenState<Unit> =
            when {
                items.itemCount > 0 ->
                    ScreenState.Content(
                        Unit,
                        isStale = refresh is LoadState.Loading,
                        partialError = refreshErrorText?.let { stringResource(R.string.subs_refresh_error) },
                    )
                refresh is LoadState.Loading -> ScreenState.Loading
                refreshError != null -> if (refreshError.isOffline()) ScreenState.NoNetwork else ScreenState.Error(refreshErrorText.orEmpty())
                else -> ScreenState.Empty
            }
        ScreenStateContent(
            state = state,
            modifier = Modifier.fillMaxSize(),
            onRetry = items::refresh,
            loading = { ListSkeleton() },
            empty = {
                EmptyState(
                    title = stringResource(R.string.subs_empty_title),
                    body = stringResource(R.string.subs_empty_body),
                    icon = Icons.Filled.Notifications,
                    ctaLabel = stringResource(R.string.subs_create),
                    onCta = onCreate,
                    illustration = if (scenes) ({ OnboardSubscribe(Modifier.widthIn(max = SCENE_MAX_WIDTH)) }) else null,
                )
            },
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = DesignTokens.Spacing.screen, end = DesignTokens.Spacing.screen, top = DesignTokens.Spacing.s, bottom = FAB_CLEARANCE),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
            ) {
                items(count = items.itemCount, key = items.itemKey { it.id }) { index ->
                    items[index]?.let { sub ->
                        SwipeDeleteBox(
                            onDelete = {
                                transient = null
                                onDelete(sub.id)
                            },
                            modifier = Modifier.animateItem().staggeredEnter(index),
                        ) {
                            SubscriptionRow(
                                subscription = sub,
                                pause = pauseStates[sub.id],
                                now = now,
                                shakes = shakes[sub.id] ?: 0,
                                onClick = { onOpen(sub.id) },
                                onPausedChange = { paused ->
                                    transientSeq++
                                    transient = TransientMini(sub.id, paused, transientSeq)
                                    onPausedChange(sub.id, paused)
                                },
                                onDelete = { onDelete(sub.id) },
                                transientMini = transient?.takeIf { it.id == sub.id && miniFree },
                            )
                        }
                    }
                }
                when (val append = items.loadState.append) {
                    LoadState.Loading -> item(key = "append-loading") { AppendLoading() }
                    is LoadState.Error -> item(key = "append-error") { AppendError(append.error.toDataError().userMessage(), items::retry) }
                    else -> if (scenes) item(key = "footer") { SentinelFooter(allPaused = allPaused(items, pauseStates)) }
                }
            }
        }
    }
}

/** True when there is at least one loaded subscription and every one of them is paused (counting taps still in flight). */
private fun allPaused(
    items: LazyPagingItems<Subscription>,
    pauseStates: Map<String, PauseUiState>,
): Boolean {
    val loaded = items.itemSnapshotList.items
    return loaded.isNotEmpty() && loaded.all { pauseStates[it.id]?.desired ?: it.isPaused }
}

/** Fills the dead space under a short list: the patrol guard, or the dozing guard when nothing is active. */
@Composable
private fun SentinelFooter(allPaused: Boolean) {
    Box(Modifier.fillMaxWidth().padding(top = DesignTokens.Spacing.l), contentAlignment = Alignment.Center) {
        if (allPaused) GuardAsleep(Modifier.widthIn(max = SCENE_MAX_WIDTH)) else SentinelPatrol(Modifier.widthIn(max = SCENE_MAX_WIDTH))
    }
}

/** What the delete snackbar carries, so the host can dress it with the sweeping sketch. */
internal class DeleteVisuals(
    override val message: String,
    override val actionLabel: String?,
) : SnackbarVisuals {
    override val withDismissAction: Boolean = false
    override val duration: SnackbarDuration = SnackbarDuration.Indefinite
}

@Composable
internal fun SubscriptionsSnackbarHost(state: SnackbarHostState) {
    SnackbarHost(state) { data ->
        val visuals = data.visuals
        if (visuals is DeleteVisuals) {
            // A surface container, not the default inverse one: the sketch ink is drawn for surfaces and vanishes on it.
            Snackbar(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                actionContentColor = MaterialTheme.colorScheme.primary,
                action = { TextButton(onClick = data::performAction) { Text(visuals.actionLabel.orEmpty()) } },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
                    // The sweep-to-bin mini: the delete confirmation's one mini.
                    SweepToBin(compact = true, description = null)
                    Text(visuals.message, Modifier.weight(1f, fill = false))
                }
            }
        } else {
            Snackbar(data)
        }
    }
}

@Composable
private fun ListSkeleton() {
    val description = stringResource(R.string.subs_loading_description)
    Column(
        Modifier.fillMaxSize().padding(DesignTokens.Spacing.screen).semantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
    ) {
        repeat(SKELETON_COUNT) {
            Column(
                Modifier.fillMaxWidth().padding(DesignTokens.Spacing.m),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
            ) {
                SkeletonBlock(Modifier.fillMaxWidth(0.6f).padding(top = 2.dp).height(24.dp))
                SkeletonBlock(Modifier.fillMaxWidth(0.85f).height(14.dp))
                SkeletonBlock(Modifier.fillMaxWidth().height(20.dp))
            }
        }
    }
}

@Composable
private fun AppendLoading() {
    Box(Modifier.fillMaxWidth().padding(DesignTokens.Spacing.l), contentAlignment = Alignment.Center) { ExpressiveLoadingIndicator() }
}

@Composable
private fun AppendError(
    message: String,
    onRetry: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = DesignTokens.Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            stringResource(R.string.subs_append_error_detail, message),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRetry) { Text(stringResource(R.string.subs_retry)) }
    }
}

private val FAB_CLEARANCE = 88.dp
private val SCENE_MAX_WIDTH = 360.dp
private const val TRANSIENT_MINI_MS = 2_500L
private const val SKELETON_COUNT = 5
private const val PULL_TIMEOUT_MS = 20_000L
