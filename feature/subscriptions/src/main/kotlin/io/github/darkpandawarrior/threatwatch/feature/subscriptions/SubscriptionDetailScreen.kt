package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import io.github.darkpandawarrior.threatwatch.core.domain.RelativeTime
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StoryRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.PivotChip
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.AllClearWave
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.PencilUnderline
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.CollapsibleSection
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.EmptyState
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ExportButton
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ExportHost
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpIconButton
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpItem
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SkeletonBlock
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.AnimatedCounter
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.SharedScopes
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.staggeredEnter
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.PartialErrorBanner
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.ScreenState
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.ScreenStateContent
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.isOffline
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.userMessage
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.model.toDataError
import java.time.Instant

/** Hilt entry point of the detail. [onOpenStory] gets the tapped match; the host opens it as a story of this subscription. */
@Composable
fun SubscriptionDetailDestination(
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onOpenStory: (subscriptionId: String, story: StoryCard) -> Unit,
    modifier: Modifier = Modifier,
    scopes: SharedScopes? = null,
    onOpenFiltered: (FeedFilters) -> Unit = {},
    onOpenSubscriptions: () -> Unit = onBack,
    viewModel: SubscriptionDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pause by viewModel.pauseState.collectAsStateWithLifecycle()
    val now by viewModel.now.collectAsStateWithLifecycle()
    val matches = viewModel.matches.collectAsLazyPagingItems()
    val categoryLabels by viewModel.categoryLabels.collectAsStateWithLifecycle()
    val matchCount by viewModel.matchCount.collectAsStateWithLifecycle()
    val activity by viewModel.activity.collectAsStateWithLifecycle()
    val export by viewModel.exportState.collectAsStateWithLifecycle()
    ExportHost(export, onSave = viewModel::saveExport, onDismiss = viewModel::dismissExport)
    // On resume, on coming back to this screen and as each minute passes on it.
    LifecycleResumeEffect(now) {
        viewModel.onShown(Instant.now())
        onPauseOrDispose {}
    }

    LaunchedEffect(pause?.lastError, pause?.reported) {
        if (pause?.lastError != null && pause?.reported == false) viewModel.onFailureShown()
    }

    val deletion by viewModel.deletion.collectAsStateWithLifecycle()
    LaunchedEffect(deletion) { if (deletion == Deletion.Done) onBack() }

    // The pager's refresh state is the matches half of the detail state; the ViewModel decides what it means.
    val refresh = matches.loadState.refresh
    val count = matches.itemCount
    LaunchedEffect(refresh, count) {
        viewModel.onMatchesState(
            when {
                count > 0 -> MatchesLoad.Loaded
                refresh is LoadState.Error -> MatchesLoad.Failed(refresh.error.toDataError())
                refresh is LoadState.Loading -> MatchesLoad.Loading
                else -> MatchesLoad.Empty
            },
        )
    }
    SubscriptionDetailScreen(
        state = state,
        pause = pause,
        now = now,
        matches = matches,
        onBack = onBack,
        onEdit = { onEdit(viewModel.id) },
        onPausedChange = viewModel::onTogglePause,
        onRetry = viewModel::retry,
        onRetryMatches = viewModel::retryMatches,
        onOpenStory = { story -> onOpenStory(viewModel.id, story) },
        modifier = modifier,
        scopes = scopes,
        categoryLabels = categoryLabels,
        matchCount = matchCount,
        onOpenFiltered = onOpenFiltered,
        onOpenSubscriptions = onOpenSubscriptions,
        activity = activity,
        onExport = { viewModel.openExport(matches.itemSnapshotList.items) },
        deletion = deletion,
        onDelete = viewModel::delete,
        onDeleteDismissed = viewModel::onDeleteDismissed,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionDetailScreen(
    state: DetailState,
    pause: PauseUiState?,
    now: Instant,
    matches: LazyPagingItems<StoryCard>,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onPausedChange: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onRetryMatches: () -> Unit,
    onOpenStory: (StoryCard) -> Unit,
    modifier: Modifier = Modifier,
    scopes: SharedScopes? = null,
    categoryLabels: Map<String, String> = emptyMap(),
    matchCount: Int? = null,
    onOpenFiltered: (FeedFilters) -> Unit = {},
    onOpenSubscriptions: () -> Unit = {},
    activity: MatchActivity? = null,
    onExport: (() -> Unit)? = null,
    deletion: Deletion = Deletion.Idle,
    onDelete: () -> Unit = {},
    onDeleteDismissed: () -> Unit = {},
) {
    val listState = rememberLazyListState()
    var askingDelete by rememberSaveable { mutableStateOf(false) }
    if (askingDelete && state is DetailState.Content) {
        DeleteDialog(
            name = state.subscription.name,
            deletion = deletion,
            onDelete = onDelete,
            onDismiss = {
                askingDelete = false
                onDeleteDismissed()
            },
        )
    }
    var openGroups by rememberSaveable { mutableStateOf(emptyList<FilterField>()) }
    // The name is the screen's heading; the top bar repeats it only once the header has scrolled away.
    val headerGone by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    if (headerGone) {
                        Text(
                            (state as? DetailState.Content)?.subscription?.name.orEmpty(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() },
                        )
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.subs_back)) } },
                actions = {
                    if (state is DetailState.Content) {
                        if (onExport != null && matches.itemCount > 0) ExportButton(onExport)
                        IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, stringResource(R.string.subs_edit)) }
                        IconButton(onClick = { askingDelete = true }) { Icon(Icons.Filled.Delete, stringResource(R.string.subs_delete_watch)) }
                    }
                    HelpIconButton(
                        title = stringResource(R.string.subs_detail_help_title),
                        items =
                            listOf(
                                HelpItem(stringResource(R.string.subs_detail_help_matches_heading), stringResource(R.string.subs_detail_help_matches_body)),
                                HelpItem(stringResource(R.string.subs_detail_help_failure_heading), stringResource(R.string.subs_detail_help_failure_body)),
                            ),
                    )
                },
            )
        },
    ) { inner ->
        val screen: ScreenState<DetailState.Content> =
            when (state) {
                DetailState.Loading -> ScreenState.Loading
                is DetailState.Error ->
                    when {
                        state.error == DataError.NotFound -> ScreenState.Empty
                        state.error.isOffline() -> ScreenState.NoNetwork
                        else -> ScreenState.Error(state.error.userMessage())
                    }
                is DetailState.Content -> ScreenState.Content(state)
            }
        ScreenStateContent(
            state = screen,
            modifier = Modifier.padding(inner).fillMaxSize(),
            onRetry = onRetry,
            loading = { DetailSkeleton() },
            // The only "empty" here is a subscription that no longer exists: no retry, it will not come back.
            empty = { GoneSubscription(onOpenSubscriptions) },
        ) { content ->
            LazyColumn(
                Modifier.fillMaxSize(),
                state = listState,
                // No side padding: the filter groups reach the edges and bring their own, every other item adds it.
                contentPadding = PaddingValues(vertical = DesignTokens.Spacing.screen),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
            ) {
                item(key = "header") {
                    SubscriptionHeader(
                        content.subscription,
                        pause,
                        now,
                        onPausedChange,
                        categoryLabels,
                        openGroups,
                        onGroupOpen = { field, open -> openGroups = if (open) openGroups + field else openGroups - field },
                        onValue = { field, value ->
                            onOpenFiltered(FeedFilters(entities = SubscriptionFilters().with(field, listOf(value))))
                        },
                    )
                }
                if (activity != null) item(key = "activity") { MatchActivityChart(activity, onRetryMatches, gutter) }
                item(key = "matches-title") { MatchesTitle(matchCount, gutter) }
                matchesSection(content.matches, matches, now, onRetryMatches, onOpenStory, onEdit, scopes)
            }
        }
    }
}

/** A subscription that no longer exists, on the detail and in the editor: the list is the only way on. */
@Composable
internal fun GoneSubscription(onOpenSubscriptions: () -> Unit) {
    EmptyState(
        title = stringResource(R.string.subs_gone_title),
        body = stringResource(R.string.subs_gone_body),
        icon = Icons.Filled.Notifications,
        ctaLabel = stringResource(R.string.subs_open_subscriptions),
        onCta = onOpenSubscriptions,
    )
}

/** The matches half of the screen, built from the ViewModel's [MatchesLoad] (and the pager for the rows). */
private fun androidx.compose.foundation.lazy.LazyListScope.matchesSection(
    load: MatchesLoad,
    items: LazyPagingItems<StoryCard>,
    now: Instant,
    onRetry: () -> Unit,
    onOpen: (StoryCard) -> Unit,
    onEditFilters: () -> Unit,
    scopes: SharedScopes?,
) {
    when {
        items.itemCount > 0 -> {
            items(count = items.itemCount, key = items.itemKey { it.activityKey }) { index ->
                items[index]?.let { story ->
                    // The row the feed and an alert draw, with its own margins.
                    StoryRow(
                        activityKey = story.activityKey,
                        title = story.title,
                        sectionLabel = story.sectionLabel,
                        publishedLabel = RelativeTime.ago(now, story.publishedAt),
                        onClick = { onOpen(story) },
                        modifier = Modifier.animateItem().staggeredEnter(index),
                        scopes = scopes,
                    )
                }
            }
            // The later pages: without this a failed one just ends the list, under a count that says there is more.
            when (val append = items.loadState.append) {
                LoadState.Loading -> item(key = "matches-append-loading") { AppendLoading() }
                is LoadState.Error ->
                    item(key = "matches-append-error") {
                        PartialErrorBanner(
                            message = stringResource(R.string.subs_append_error_detail, append.error.toDataError().userMessage()),
                            onRetry = items::retry,
                            modifier = gutter,
                        )
                    }
                is LoadState.NotLoading -> Unit
            }
        }
        load is MatchesLoad.Failed ->
            item(key = "matches-failed") {
                PartialErrorBanner(
                    message = stringResource(R.string.subs_matches_failed, load.error.userMessage()),
                    onRetry = onRetry,
                    modifier = gutter,
                )
            }
        load is MatchesLoad.Empty ->
            item(key = "matches-empty") {
                EmptyState(
                    title = stringResource(R.string.subs_matches_empty_title),
                    body = stringResource(R.string.subs_matches_empty_body),
                    icon = Icons.Filled.Search,
                    ctaLabel = stringResource(R.string.subs_edit_filters),
                    onCta = onEditFilters,
                    illustration = { AllClearWave(Modifier.widthIn(max = SCENE_MAX_WIDTH)) },
                    // At least this tall; larger text takes what it needs.
                    modifier = gutter.heightIn(min = EMPTY_HEIGHT),
                )
            }
        else ->
            items(count = SKELETON_ROWS, key = { "matches-skeleton-$it" }) {
                SkeletonBlock(gutter.fillMaxWidth().height(SKELETON_ROW_HEIGHT), DesignTokens.Shape.card)
            }
    }
}

@Composable
private fun SubscriptionHeader(
    subscription: Subscription,
    pause: PauseUiState?,
    now: Instant,
    onPausedChange: (Boolean) -> Unit,
    categoryLabels: Map<String, String>,
    openGroups: List<FilterField>,
    onGroupOpen: (FilterField, Boolean) -> Unit,
    onValue: (FilterField, String) -> Unit,
) {
    val paused = pause?.desired ?: subscription.isPaused
    Column {
        Column(gutter, verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
            Text(subscription.name, style = MaterialTheme.typography.headlineSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        cadenceText(subscription.cadence, subscription.timezone),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    fireStatus(subscription, paused, now)?.let {
                        Text(it, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                // "Paused" is said by the status on the left; on is said here, so the switch is never the only sign.
                if (!paused) {
                    Text(
                        stringResource(R.string.subs_state_active),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = DesignTokens.Spacing.s),
                    )
                }
                PauseSwitch(paused = paused, syncing = pause?.syncing == true, name = subscription.name, onPausedChange = onPausedChange)
            }
            // The switch has snapped back by now; without this it would look like the tap did nothing.
            if (pause?.lastError != null) {
                val message = if (paused) R.string.subs_resume_failed else R.string.subs_pause_failed
                PartialErrorBanner(stringResource(message, subscription.name), onRetry = { onPausedChange(!paused) })
            }
        }
        FilterField.entries.forEach { field ->
            // What is filtered on (a category's key) beside what it is called.
            val values =
                subscription.filters[field].map { raw ->
                    raw to if (field == FilterField.Categories) categoryLabels[raw] ?: raw else raw
                }
            if (values.isNotEmpty()) {
                FilterGroup(
                    label = field.label(),
                    values = values,
                    monospace = field == FilterField.Techniques,
                    open = field in openGroups,
                    onOpenChange = { onGroupOpen(field, it) },
                    onValue = { onValue(field, it) },
                )
            }
        }
    }
}

/** One filter's values: closed it names the first few, open it shows them all as chips. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterGroup(
    label: String,
    values: List<Pair<String, String>>,
    monospace: Boolean,
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    onValue: (String) -> Unit,
) {
    val first = values.take(SUMMARY_VALUES).joinToString(", ") { it.second }
    val rest = values.size - SUMMARY_VALUES
    CollapsibleSection(
        title = label,
        expanded = open,
        onExpandedChange = onOpenChange,
        count = values.size,
        summary = if (rest > 0) stringResource(R.string.subs_filter_values_more, first, rest) else first,
    ) {
        FlowRow(
            gutter.padding(bottom = DesignTokens.Spacing.s),
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
        ) {
            values.forEachIndexed { index, (raw, name) ->
                PivotChip(name, onClick = { onValue(raw) }, modifier = Modifier.staggeredEnter(index), monospace = monospace)
            }
        }
    }
}

@Composable
private fun MatchesTitle(
    count: Int?,
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(top = DesignTokens.Spacing.m).width(IntrinsicSize.Max)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(stringResource(R.string.subs_matches_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            if (count != null) {
                Spacer(Modifier.width(DesignTokens.Spacing.s))
                AnimatedCounter(count, style = MaterialTheme.typography.titleMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
            }
        }
        PencilUnderline(key = "subs_matches")
    }
}

@Composable
private fun DetailSkeleton() {
    val description = stringResource(R.string.subs_loading_description)
    Column(
        Modifier.fillMaxSize().padding(DesignTokens.Spacing.screen).semantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m),
    ) {
        SkeletonBlock(Modifier.fillMaxWidth(0.7f).height(32.dp))
        SkeletonBlock(Modifier.fillMaxWidth(0.9f).height(16.dp))
        SkeletonBlock(Modifier.fillMaxWidth().height(40.dp))
        repeat(SKELETON_ROWS) { SkeletonBlock(Modifier.fillMaxWidth().height(SKELETON_ROW_HEIGHT), DesignTokens.Shape.card) }
    }
}

private val gutter = Modifier.padding(horizontal = DesignTokens.Spacing.screen)
private const val SUMMARY_VALUES = 3
private val EMPTY_HEIGHT = 340.dp
private val SCENE_MAX_WIDTH = 360.dp
private val SKELETON_ROW_HEIGHT = 76.dp
private const val SKELETON_ROWS = 3

/** It cannot be left while the delete is running, so its answer is always seen. A failure stays here to be tried again. */
@Composable
private fun DeleteDialog(
    name: String,
    deletion: Deletion,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val free = deletion !is Deletion.Running && deletion !is Deletion.Done
    AlertDialog(
        onDismissRequest = { if (free) onDismiss() },
        title = { Text(stringResource(R.string.subs_delete_title, name)) },
        text = {
            if (deletion is Deletion.Failed) {
                Text(
                    stringResource(R.string.subs_delete_failed_why, deletion.error.userMessage()),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error,
                )
            } else {
                Text(stringResource(R.string.subs_delete_body))
            }
        },
        confirmButton = {
            TextButton(onClick = onDelete, enabled = free, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                Text(stringResource(if (free) R.string.subs_action_delete else R.string.subs_deleting))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = free) { Text(stringResource(R.string.subs_keep_watch)) } },
    )
}
