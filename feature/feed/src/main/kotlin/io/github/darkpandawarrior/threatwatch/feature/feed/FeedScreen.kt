package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.State
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.CountUpCounter
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.rememberHeartbeat
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.PencilUnderline
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.ProvideBoil
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.SentinelHero
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.res.pluralStringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.BugHunt
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.DetectiveSearch
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.LocalFullSceneBusy
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExpandedFullScreenSearchBar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ChipOption
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.EmptyState
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpIconButton
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpItem
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionChipRow
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StoryCard
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StoryCardSkeleton
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.ExpressiveLoadingIndicator
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.ExpressivePullToRefreshIndicator
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.MorphingFab
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.PulseDot
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.SharedScopes
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.staggeredEnter
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.ScreenState
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.ScreenStateContent
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.isOffline
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.userMessage
import io.github.darkpandawarrior.threatwatch.core.domain.RelativeTime
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard as StoryCardModel
import io.github.darkpandawarrior.threatwatch.core.model.toDataError
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

/** Hilt entry point of the feed. [onOpenStory] gets the card so the detail can show its title at once. */
@Composable
fun FeedDestination(
    onOpenStory: (StoryCardModel) -> Unit,
    modifier: Modifier = Modifier,
    scopes: SharedScopes? = null,
    onOpenSettings: (() -> Unit)? = null,
    searchRequested: Boolean = false,
    onSearchRequestHandled: () -> Unit = {},
    viewModel: FeedViewModel = hiltViewModel(),
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val section by viewModel.selectedSection.collectAsStateWithLifecycle()
    val sections by viewModel.sections.collectAsStateWithLifecycle()
    val total by viewModel.total.collectAsStateWithLifecycle()
    val offlineSince by viewModel.offlineSince.collectAsStateWithLifecycle()
    val items = viewModel.feed.collectAsLazyPagingItems()
    FeedScreen(
        items = items,
        initialQuery = query,
        total = total,
        offlineSince = offlineSince,
        sections = sections,
        selectedSection = section,
        onQueryChange = viewModel::onQueryChange,
        onSectionSelected = viewModel::onSectionSelected,
        onRetrySections = viewModel::loadSections,
        onOpenStory = onOpenStory,
        modifier = modifier,
        scopes = scopes,
        onOpenSettings = onOpenSettings,
        searchRequested = searchRequested,
        onSearchRequestHandled = onSearchRequestHandled,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    items: LazyPagingItems<StoryCardModel>,
    initialQuery: String,
    total: Int?,
    offlineSince: Instant?,
    sections: SectionsState,
    selectedSection: String?,
    onQueryChange: (String) -> Unit,
    onSectionSelected: (String?) -> Unit,
    onRetrySections: () -> Unit,
    onOpenStory: (StoryCardModel) -> Unit,
    modifier: Modifier = Modifier,
    scopes: SharedScopes? = null,
    onOpenSettings: (() -> Unit)? = null,
    searchRequested: Boolean = false,
    onSearchRequestHandled: () -> Unit = {},
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // The text box owns what is typed; the ViewModel just follows it (and debounces).
    val textState = rememberTextFieldState(initialQuery)
    LaunchedEffect(textState) { snapshotFlow { textState.text.toString() }.collect(onQueryChange) }
    val searchBarState = rememberSearchBarState()
    val queryText = textState.text.toString()
    val searchExpanded = searchBarState.currentValue == SearchBarValue.Expanded
    // The Search app shortcut: open the search bar once, then tell the host it was handled.
    LaunchedEffect(searchRequested) {
        if (searchRequested) {
            searchBarState.animateToExpanded()
            onSearchRequestHandled()
        }
    }

    // The hero is the screen's one full scene while there are stories to show. When the list brings its own (the first
    // load's bug hunt, the empty search's detective, a failure's wire fixer), the stage steps aside and the masthead shrinks.
    val stage = items.itemCount > 0 && !searchExpanded && !LocalFullSceneBusy.current
    val density = LocalDensity.current
    val heroTargetPx = with(density) { heroHeight(stage, density.fontScale).toPx() + WindowInsets.statusBars.getTop(density) }
    val hero = rememberHeroCollapse(heroTargetPx)
    val heroShownPx = animateFloatAsState(heroTargetPx, tween(HERO_RESIZE_MS), label = "heroHeight")

    val showTop by remember { derivedStateOf { listState.firstVisibleItemIndex > SHOW_TOP_AFTER } }

    // The guard reacts when the story count rises while the screen is on top, and when the user pulls to refresh.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var reactKey by remember { mutableIntStateOf(0) }
    var lastTotal by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(total) {
        if (shouldReactToTotal(lastTotal, total, lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))) reactKey++
        lastTotal = total
    }
    val ransomwareLabel = remember(sections) { (sections as? SectionsState.Loaded)?.sections?.firstOrNull { it.key == RANSOMWARE_SECTION }?.label }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            FeedHero(hero, heroShownPx, total, reactKey, stage, onOpenSettings)
            val inputField =
                @Composable {
                    SearchBarDefaults.InputField(
                        textFieldState = textState,
                        searchBarState = searchBarState,
                        onSearch = { scope.launch { searchBarState.animateToCollapsed() } },
                        placeholder = { Text(stringResource(R.string.feed_search_hint)) },
                        leadingIcon = {
                            if (searchBarState.currentValue == SearchBarValue.Expanded) {
                                IconButton(onClick = { scope.launch { searchBarState.animateToCollapsed() } }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.feed_search_back))
                                }
                            } else {
                                Icon(Icons.Filled.Search, contentDescription = null)
                            }
                        },
                        trailingIcon = {
                            if (queryText.isNotEmpty()) {
                                IconButton(onClick = { textState.clearText() }) {
                                    Icon(Icons.Filled.Close, stringResource(R.string.feed_search_clear))
                                }
                            }
                        },
                    )
                }
            SearchBar(
                state = searchBarState,
                inputField = inputField,
                modifier = Modifier.fillMaxWidth().padding(horizontal = DesignTokens.Spacing.screen),
            )
            ExpandedFullScreenSearchBar(state = searchBarState, inputField = inputField) {
                // The same paged results, so they update as you type. No shared scopes here: the card in
                // the list behind owns the shared keys, and two owners of one key is an error.
                StoryList(items, queryText, offlineSince, rememberLazyListState(), { textState.clearText() }, onOpenStory, null, ransomwareLabel, true, Modifier)
            }
            SectionsRow(sections, selectedSection, onSectionSelected, onRetrySections)
            FeedBody(items, queryText, offlineSince, listState, { textState.clearText() }, onOpenStory, scopes, ransomwareLabel, !searchExpanded, onRetrySections, { reactKey++ }, hero.connection, Modifier.weight(1f))
        }
        MorphingFab(
            visible = showTop,
            onClick = {
                hero.offsetPx = 0f
                scope.launch { listState.animateScrollToItem(0) }
            },
            icon = Icons.Filled.KeyboardArrowUp,
            contentDescription = stringResource(io.github.darkpandawarrior.threatwatch.core.designsystem.R.string.ds_scroll_top),
            modifier = Modifier.align(Alignment.BottomEnd).padding(DesignTokens.Spacing.l),
        )
    }
}

/**
 * The masthead: the guard's stage behind, a live dot that pings in step with it, the title with a pencil rule drawn on
 * under it, and a story count that counts up the first time. Collapses on scroll. [shownPx] is the animated open height
 * (it glides when the stage comes or goes); [hero] holds the scroll offset on top of it.
 */
@Composable
private fun FeedHero(
    hero: HeroCollapse,
    shownPx: State<Float>,
    total: Int?,
    reactKey: Int,
    stage: Boolean,
    onOpenSettings: (() -> Unit)?,
) {
    val statusTop = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
    // Once it has faded out there is nothing to see, so the scene leaves and every clock under it stops.
    val gone by remember(hero) { derivedStateOf { hero.fraction >= HERO_GONE } }
    // The reduced-motion switch is what stops the heartbeat and the pencil rule, so it doubles as "off screen".
    CompositionLocalProvider(LocalReducedMotion provides (LocalReducedMotion.current || gone)) {
    val beat = rememberHeartbeat()
    Box(
        Modifier
            .fillMaxWidth()
            .clipToBounds()
            .layout { measurable, constraints ->
                val open = shownPx.value.roundToInt()
                val full = measurable.measure(constraints.copy(minHeight = open, maxHeight = open))
                val height = (open + hero.offsetPx).roundToInt().coerceAtLeast(0)
                layout(full.width, height) {
                    // Parallax: the content moves at half the speed of the scroll, so it seems to recede.
                    full.placeRelative(0, ((height - full.height) * 0.5f).roundToInt())
                }
            }.graphicsLayer { alpha = 1f - hero.fraction * HERO_FADE },
    ) {
        if (stage && !gone) {
            // The LIVE dot sits 16dp in plus its own 12dp radius, and half of a 48dp row below the status bar.
            SentinelHero(beat, DpOffset(DesignTokens.Spacing.screen + LIVE_DOT_RADIUS, statusTop + LIVE_ROW_HALF), Modifier.matchParentSize(), reactKey)
        }
        Column(
            Modifier.fillMaxSize().padding(start = DesignTokens.Spacing.screen, end = DesignTokens.Spacing.xs, top = statusTop),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(LIVE_ROW_HALF * 2)) {
                PulseDot(beat = beat)
                Text(
                    stringResource(R.string.feed_live),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                if (onOpenSettings != null) {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.feed_settings))
                    }
                }
                HelpIconButton(
                    title = stringResource(R.string.feed_help_title),
                    items =
                        listOf(
                            HelpItem(stringResource(R.string.feed_help_feed_heading), stringResource(R.string.feed_help_feed_body)),
                            HelpItem(stringResource(R.string.feed_help_search_heading), stringResource(R.string.feed_help_search_body)),
                            HelpItem(stringResource(R.string.feed_help_sections_heading), stringResource(R.string.feed_help_sections_body)),
                            HelpItem(stringResource(R.string.feed_help_tlp_heading), stringResource(R.string.feed_help_tlp_body)),
                        ),
                )
            }
            Column(Modifier.width(IntrinsicSize.Max)) {
                Text(
                    stringResource(R.string.feed_title),
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.semantics { heading() },
                )
                PencilUnderline(key = "feed_title")
            }
            if (total != null) {
                val description = stringResource(R.string.feed_stories_description, total)
                var counted by rememberSaveable { mutableStateOf(false) }
                Row(
                    verticalAlignment = Alignment.Bottom,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = description },
                ) {
                    CountUpCounter(
                        total,
                        firstShown = counted,
                        onCountedUp = { counted = true },
                        style = MaterialTheme.typography.titleLarge.copy(color = MaterialTheme.colorScheme.primary),
                    )
                    Text(
                        " " + pluralStringResource(R.plurals.feed_stories_suffix, total),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun SectionsRow(
    sections: SectionsState,
    selected: String?,
    onSelect: (String?) -> Unit,
    onRetry: () -> Unit,
) {
    if (sections !is SectionsState.Loaded) return // loading or failed: the feed still works unfiltered
    val options = remember(sections) { listOf(ChipOption(null, "")) + sections.sections.map { ChipOption(it.key, it.label) } }
    val allLabel = stringResource(R.string.feed_section_all)
    SectionChipRow(
        options = options.map { if (it.key == null) it.copy(label = allLabel) else it },
        selectedKey = selected,
        onSelect = onSelect,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Pull-to-refresh around the state-switched list. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedBody(
    items: LazyPagingItems<StoryCardModel>,
    query: String,
    offlineSince: Instant?,
    listState: LazyListState,
    onClearSearch: () -> Unit,
    onOpenStory: (StoryCardModel) -> Unit,
    scopes: SharedScopes?,
    ransomwareLabel: String?,
    showScenes: Boolean,
    onRetrySections: () -> Unit,
    onPulled: () -> Unit,
    heroScroll: NestedScrollConnection,
    modifier: Modifier,
) {
    val pullState = rememberPullToRefreshState()
    var pulling by remember { mutableStateOf(false) }
    // "Refreshing" for the spinner means the user pulled and the reload has not finished, not "any reload"
    // (typing a search also reloads, and must not look like a pull).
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
            onPulled()
            items.refresh()
            onRetrySections()
        },
        modifier = modifier,
        state = pullState,
        indicator = { ExpressivePullToRefreshIndicator(pullState, pulling, Modifier.align(Alignment.TopCenter)) },
    ) {
        // Inside the pull box on purpose: a drag at the top then reopens the masthead first and pulls only after that.
        Box(Modifier.nestedScroll(heroScroll)) {
            StoryList(items, query, offlineSince, listState, onClearSearch, onOpenStory, scopes, ransomwareLabel, showScenes, Modifier)
        }
    }
}

/** Maps the paging load states onto the shared [ScreenState] host, then draws the list. */
@Composable
private fun StoryList(
    items: LazyPagingItems<StoryCardModel>,
    query: String,
    offlineSince: Instant?,
    listState: LazyListState,
    onClearSearch: () -> Unit,
    onOpenStory: (StoryCardModel) -> Unit,
    scopes: SharedScopes?,
    ransomwareLabel: String?,
    showScenes: Boolean,
    modifier: Modifier,
) {
    // One full scene per screen: none while the splash sketch is up, and the hidden list behind an open search stays plain.
    val scenes = showScenes && !LocalFullSceneBusy.current
    val refresh = items.loadState.refresh
    val refreshError = (refresh as? LoadState.Error)?.error?.toDataError()
    val refreshErrorText = refreshError?.userMessage()
    // A failed refresh with a saved copy on screen is the offline case: its own banner, not the generic one.
    val offlineNotice = offlineSince?.let { stringResource(R.string.feed_offline_banner, rememberClockTime(it)) }
    val state: ScreenState<Unit> =
        when {
            items.itemCount > 0 ->
                ScreenState.Content(
                    Unit,
                    isStale = refresh is LoadState.Loading,
                    partialError = refreshErrorText?.takeIf { offlineNotice == null }?.let { stringResource(R.string.feed_refresh_error) },
                    offlineNotice = offlineNotice,
                )
            refresh is LoadState.Loading -> ScreenState.Loading
            refreshError != null -> if (refreshError.isOffline()) ScreenState.NoNetwork else ScreenState.Error(refreshErrorText.orEmpty())
            else -> ScreenState.Empty
        }
    val now = remember(refresh) { Instant.now() }
    ScreenStateContent(
        state = state,
        modifier = modifier.fillMaxSize(),
        onRetry = items::refresh,
        loading = { LoadingSkeleton(scenes) },
        empty = {
            if (query.isBlank()) {
                EmptyState(stringResource(R.string.feed_empty_title), body = stringResource(R.string.feed_empty_body), icon = Icons.Filled.Search)
            } else {
                EmptyState(
                    title = stringResource(R.string.feed_empty_search_title, query.trim()),
                    body = stringResource(R.string.feed_empty_search_body),
                    icon = Icons.Filled.Search,
                    ctaLabel = stringResource(R.string.feed_empty_search_cta),
                    onCta = onClearSearch,
                    illustration = if (scenes) ({ DetectiveSearch(Modifier.widthIn(max = SCENE_MAX_WIDTH)) }) else null,
                )
            }
        },
    ) {
        ProvideBoil {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(DesignTokens.Spacing.screen),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m),
        ) {
            items(count = items.itemCount, key = items.itemKey { it.activityKey }) { index ->
                items[index]?.let { story ->
                    StoryCard(
                        activityKey = story.activityKey,
                        title = story.title,
                        atAGlance = story.atAGlance,
                        sectionLabel = story.sectionLabel,
                        publishedLabel = RelativeTime.ago(now, story.publishedAt),
                        readTimeMinutes = story.readTimeMinutes,
                        onClick = { onOpenStory(story) },
                        scopes = scopes,
                        ransomware = ransomwareLabel != null && story.sectionLabel == ransomwareLabel,
                        modifier = Modifier.animateItem().staggeredEnter(index),
                    )
                }
            }
            when (val append = items.loadState.append) {
                LoadState.Loading -> item(key = "append-loading") { AppendLoading() }
                is LoadState.Error -> item(key = "append-error") { AppendError(append.error.toDataError().userMessage(), items::retry) }
                else -> Unit
            }
        }
        }
    }
}

@Composable
private fun LoadingSkeleton(scenes: Boolean) {
    val description = stringResource(R.string.feed_loading_description)
    Column(
        Modifier.fillMaxSize().padding(DesignTokens.Spacing.screen).semantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m),
    ) {
        // The bug hunt is the one full scene while the first page loads; two cards under it keep the layout honest.
        if (scenes) BugHunt(Modifier.widthIn(max = SCENE_MAX_WIDTH).align(Alignment.CenterHorizontally))
        repeat(if (scenes) SKELETON_WITH_SCENE else SKELETON_COUNT) { StoryCardSkeleton() }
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
            stringResource(R.string.feed_append_error_detail, message),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRetry) { Text(stringResource(io.github.darkpandawarrior.threatwatch.core.designsystem.R.string.ds_retry)) }
    }
}

private val HERO_STAGE_HEIGHT = 232.dp
private val HERO_PLAIN_HEIGHT = 128.dp
private val HERO_LARGE_TEXT_EXTRA = 70.dp
private val LIVE_DOT_RADIUS = 12.dp
private val LIVE_ROW_HALF = 24.dp
private const val HERO_RESIZE_MS = 350

/** How fast the masthead fades as it collapses, and the point where it has faded out. */
private const val HERO_FADE = 1.3f
private const val HERO_GONE = 1f / HERO_FADE

/** The open height of the masthead: the stage's, or just the text's; both grow with the user's font size. */
private fun heroHeight(
    stage: Boolean,
    fontScale: Float,
): Dp = (if (stage) HERO_STAGE_HEIGHT else HERO_PLAIN_HEIGHT) + HERO_LARGE_TEXT_EXTRA * (fontScale - 1f).coerceAtLeast(0f)
private val SCENE_MAX_WIDTH = 360.dp
private const val SHOW_TOP_AFTER = 4
private const val SKELETON_COUNT = 4
private const val SKELETON_WITH_SCENE = 2
private const val RANSOMWARE_SECTION = "ransomware_activity"
private const val PULL_TIMEOUT_MS = 20_000L

/** "14:05" in the user's locale and zone: when the saved copy was fetched. */
@Composable
private fun rememberClockTime(at: Instant): String {
    val formatter = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault()) }
    return remember(at) { formatter.format(at) }
}
