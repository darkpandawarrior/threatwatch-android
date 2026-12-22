package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalConfiguration
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ActiveFilterRow
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.CollapsibleHeader
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.FilterButton
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionIndexBar
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.motionEffectsSpring
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.motionSpatialSpring
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import kotlinx.coroutines.delay
import java.time.LocalDate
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
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberSearchBarState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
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
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val collapsedDays by viewModel.collapsedDays.collectAsStateWithLifecycle()
    val pickerField by viewModel.pickerField.collectAsStateWithLifecycle()
    val pickerQuery by viewModel.pickerQuery.collectAsStateWithLifecycle()
    // Only an open picker subscribes, so a closed one looks nothing up.
    val pickerOptions = if (pickerField != null) viewModel.pickerOptions.collectAsStateWithLifecycle().value else PickerState.Loading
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
        filters = filters,
        onFiltersChange = viewModel::onFiltersChange,
        collapsedDays = collapsedDays,
        onToggleDay = viewModel::onToggleDay,
        picker = PickerUi(pickerField, pickerQuery, pickerOptions),
        onPicker = viewModel::onPicker,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    items: LazyPagingItems<FeedRow>,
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
    filters: FeedFilters = FeedFilters(),
    onFiltersChange: (FeedFilters) -> Unit = {},
    collapsedDays: Set<LocalDate> = emptySet(),
    onToggleDay: (LocalDate) -> Unit = {},
    picker: PickerUi = PickerUi(),
    onPicker: (PickerEvent) -> Unit = {},
    now: () -> Instant = Instant::now,
) {
    var showFilters by rememberSaveable { mutableStateOf(false) }
    val reduced = LocalReducedMotion.current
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
                        // One line even at large font sizes, so the box does not grow and push the list down.
                        placeholder = { Text(stringResource(R.string.feed_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
            Row(
                Modifier.fillMaxWidth().padding(start = DesignTokens.Spacing.screen, end = DesignTokens.Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchBar(state = searchBarState, inputField = inputField, modifier = Modifier.weight(1f))
                FilterButton(filters.activeCount, onClick = { showFilters = true })
            }
            ExpandedFullScreenSearchBar(state = searchBarState, inputField = inputField) {
                // The same paged results, so they update as you type. No shared scopes here: the card in
                // the list behind owns the shared keys, and two owners of one key is an error.
                StoryList(
                    items = items,
                    query = queryText,
                    filtered = !filters.isEmpty,
                    collapsedDays = collapsedDays,
                    offlineSince = offlineSince,
                    listState = rememberLazyListState(),
                    onClearSearch = { textState.clearText() },
                    onClearFilters = { onFiltersChange(FeedFilters()) },
                    onToggleDay = onToggleDay,
                    onOpenStory = onOpenStory,
                    scopes = null,
                    ransomwareLabel = ransomwareLabel,
                    showScenes = true,
                    now = now,
                )
            }
            SectionsRow(sections, selectedSection, onSectionSelected, onRetrySections)
            ActiveFilters(filters, onFiltersChange)
            DayIndex(items, listState, now) { index ->
                // Jumping down the list folds the masthead away, as scrolling there by hand would.
                hero.offsetPx = if (index == 0) 0f else -hero.maxPx
                scope.launch { if (reduced) listState.scrollToItem(index) else listState.animateScrollToItem(index) }
            }
            FeedBody(items, hero.connection, onPulled = { reactKey++ }, onRetrySections = onRetrySections, modifier = Modifier.weight(1f)) {
                StoryList(
                    items = items,
                    query = queryText,
                    filtered = !filters.isEmpty,
                    collapsedDays = collapsedDays,
                    offlineSince = offlineSince,
                    listState = listState,
                    onClearSearch = { textState.clearText() },
                    onClearFilters = { onFiltersChange(FeedFilters()) },
                    onToggleDay = onToggleDay,
                    onOpenStory = onOpenStory,
                    scopes = scopes,
                    ransomwareLabel = ransomwareLabel,
                    showScenes = !searchExpanded,
                    now = now,
                )
            }
        }
        MorphingFab(
            visible = showTop,
            onClick = {
                hero.offsetPx = 0f
                scope.launch { if (reduced) listState.scrollToItem(0) else listState.animateScrollToItem(0) }
            },
            icon = Icons.Filled.KeyboardArrowUp,
            contentDescription = stringResource(io.github.darkpandawarrior.threatwatch.core.designsystem.R.string.ds_scroll_top),
            modifier = Modifier.align(Alignment.BottomEnd).padding(DesignTokens.Spacing.l),
        )
    }
    if (showFilters) {
        FeedFilterSheet(
            filters = filters,
            // Only a filtered list is sure to have counted itself, and only once it has finished loading.
            matches = total.takeIf { !filters.isEmpty && items.loadState.refresh is LoadState.NotLoading },
            onFiltersChange = onFiltersChange,
            picker = picker,
            onPicker = onPicker,
            onDismiss = { showFilters = false },
        )
    }
}

/** The filters that are on, each removable, with one tap to drop them all. Takes no space when there are none. */
@Composable
private fun ActiveFilters(
    filters: FeedFilters,
    onFiltersChange: (FeedFilters) -> Unit,
) {
    val active = activeFilters(filters)
    if (active.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        ActiveFilterRow(
            active.map { it.first },
            onRemove = { removed -> active.firstOrNull { it.first.id == removed.id }?.let { onFiltersChange(it.second) } },
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { onFiltersChange(FeedFilters()) }) {
            Text(stringResource(io.github.darkpandawarrior.threatwatch.core.designsystem.R.string.ds_filter_clear_all))
        }
    }
}

/**
 * A chip per day that has been loaded; a tap scrolls to its heading. Days not fetched yet are not offered.
 * Shown once there are two days to move between.
 */
@Composable
private fun DayIndex(
    items: LazyPagingItems<FeedRow>,
    listState: LazyListState,
    now: () -> Instant,
    onJump: (Int) -> Unit,
) {
    // Derived, so scrolling recomposes this row only when the day at the top changes.
    val days by remember(items) { derivedStateOf { items.itemSnapshotList.items.filterIsInstance<FeedRow.Day>() } }
    if (days.size < 2) return
    val current by remember(items, listState) {
        derivedStateOf {
            val rows = items.itemSnapshotList
            (minOf(listState.firstVisibleItemIndex, rows.lastIndex) downTo 0).firstNotNullOfOrNull { rows[it] as? FeedRow.Day }?.key
        }
    }
    val today = remember(days) { now().atZone(ZoneId.systemDefault()).toLocalDate() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Filled.DateRange,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = DesignTokens.Spacing.screen),
        )
        SectionIndexBar(
            sections = days.map { ChipOption(it.key, dayLabel(it.day, today)) },
            currentKey = current,
            onJump = { key ->
                val index = items.itemSnapshotList.indexOfFirst { it?.key == key }
                if (index >= 0) onJump(index)
            },
            modifier = Modifier.weight(1f),
        )
    }
}

/** "Today", "Yesterday", then the date in the user's locale. */
@Composable
private fun dayLabel(
    day: LocalDate,
    today: LocalDate,
): String {
    val locale = LocalConfiguration.current.locales[0]
    return when (day) {
        today -> stringResource(R.string.feed_day_today)
        today.minusDays(1) -> stringResource(R.string.feed_day_yesterday)
        else -> remember(day, locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(day) }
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
                            HelpItem(stringResource(R.string.feed_help_filters_heading), stringResource(R.string.feed_help_filters_body)),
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
    items: LazyPagingItems<FeedRow>,
    heroScroll: NestedScrollConnection,
    onPulled: () -> Unit,
    onRetrySections: () -> Unit,
    modifier: Modifier,
    content: @Composable () -> Unit,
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
        Box(Modifier.nestedScroll(heroScroll)) { content() }
    }
}

/** Maps the paging load states onto the shared [ScreenState] host, then draws the list. */
@Composable
private fun StoryList(
    items: LazyPagingItems<FeedRow>,
    query: String,
    filtered: Boolean,
    collapsedDays: Set<LocalDate>,
    offlineSince: Instant?,
    listState: LazyListState,
    onClearSearch: () -> Unit,
    onClearFilters: () -> Unit,
    onToggleDay: (LocalDate) -> Unit,
    onOpenStory: (StoryCardModel) -> Unit,
    scopes: SharedScopes?,
    ransomwareLabel: String?,
    showScenes: Boolean,
    now: () -> Instant,
) {
    // One full scene per screen: none while the splash sketch is up, and the hidden list behind an open search stays plain.
    val scenes = showScenes && !LocalFullSceneBusy.current
    val refresh = items.loadState.refresh
    val refreshError = (refresh as? LoadState.Error)?.error?.toDataError()
    val refreshErrorText = refreshError?.userMessage()
    // A failed refresh with a saved copy on screen is the offline case: its own banner, not the generic one.
    val offlineNotice = offlineSince?.let { stringResource(R.string.feed_offline_banner, rememberClockTime(it)) }
    val restoring = restoringScroll(items, listState)
    val state: ScreenState<Unit> =
        when {
            restoring -> ScreenState.Loading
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
    val at = remember(refresh) { now() }
    val today = remember(at) { at.atZone(ZoneId.systemDefault()).toLocalDate() }
    ScreenStateContent(
        state = state,
        modifier = Modifier.fillMaxSize(),
        onRetry = items::refresh,
        // While paging back to a saved position the hero is still up, and it is the screen's one scene.
        loading = { LoadingSkeleton(scenes && !restoring) },
        empty = { NoStories(query, filtered, scenes, onClearSearch, onClearFilters) },
    ) {
        ProvideBoil {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                // Nothing above the first row: a pinned day heading would let cards show through the gap.
                contentPadding = PaddingValues(bottom = DesignTokens.Spacing.screen),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m),
            ) {
                val rows = items.itemSnapshotList
                // Reading through [items] is what tells Paging how far down the user is.
                fun touch(index: Int) {
                    if (index < items.itemCount) items[index]
                }
                var next = 0

                fun storiesUpTo(end: Int) {
                    val first = next
                    if (end <= first) return
                    items(count = end - first, key = { rows[first + it]!!.key }, contentType = { CONTENT_STORY }) { offset ->
                        val index = first + offset
                        touch(index)
                        (rows[index] as? FeedRow.Story)?.card?.let { story ->
                            StoryCard(
                                activityKey = story.activityKey,
                                title = story.title,
                                atAGlance = story.atAGlance,
                                sectionLabel = story.sectionLabel,
                                publishedLabel = RelativeTime.ago(at, story.publishedAt),
                                readTimeMinutes = story.readTimeMinutes,
                                onClick = { onOpenStory(story) },
                                scopes = scopes,
                                ransomware = ransomwareLabel != null && story.sectionLabel == ransomwareLabel,
                                modifier =
                                    Modifier
                                        .animateItem(motionEffectsSpring(), motionSpatialSpring(), motionEffectsSpring())
                                        .padding(horizontal = DesignTokens.Spacing.screen)
                                        .staggeredEnter(index),
                            )
                        }
                    }
                }
                for (index in rows.indices) {
                    val row = rows[index] as? FeedRow.Day ?: continue
                    storiesUpTo(index)
                    stickyHeader(key = row.key, contentType = CONTENT_DAY) {
                        touch(index)
                        CollapsibleHeader(
                            title = dayLabel(row.day, today),
                            expanded = row.day !in collapsedDays,
                            onExpandedChange = { onToggleDay(row.day) },
                            modifier = Modifier.background(MaterialTheme.colorScheme.background),
                        )
                    }
                    next = index + 1
                }
                storiesUpTo(rows.size)
                when (val append = items.loadState.append) {
                    LoadState.Loading -> item(key = "append-loading") { AppendLoading() }
                    is LoadState.Error -> item(key = "append-error") { AppendError(append.error.toDataError().userMessage(), items::retry) }
                    else -> Unit
                }
            }
        }
    }
}

/**
 * Process death keeps the list's scroll index but none of the pages, and drawing a short list would clamp the index
 * away. So while the saved row is not loaded yet, keep asking for the next page and report true.
 */
@Composable
private fun restoringScroll(
    items: LazyPagingItems<FeedRow>,
    listState: LazyListState,
): Boolean {
    val target = remember { listState.firstVisibleItemIndex }
    var done by remember { mutableStateOf(target == 0) }
    if (done) return false
    val append = items.loadState.append
    val restoring = items.itemCount in 1..target && append !is LoadState.Error && !append.endOfPaginationReached
    if (restoring) {
        LaunchedEffect(items.itemCount) { if (items.itemCount > 0) items[items.itemCount - 1] }
        // A page that never comes must not leave the screen loading for good.
        LaunchedEffect(Unit) {
            delay(RESTORE_TIMEOUT_MS)
            done = true
        }
    } else if (items.itemCount > 0) {
        SideEffect { done = true }
    }
    return restoring
}

/** Why the list is empty, with the one tap that widens it again. */
@Composable
private fun NoStories(
    query: String,
    filtered: Boolean,
    scenes: Boolean,
    onClearSearch: () -> Unit,
    onClearFilters: () -> Unit,
) {
    if (query.isBlank() && !filtered) {
        EmptyState(stringResource(R.string.feed_empty_title), body = stringResource(R.string.feed_empty_body), icon = Icons.Filled.Search)
        return
    }
    EmptyState(
        title =
            if (query.isBlank()) {
                stringResource(R.string.feed_filtered_empty_title)
            } else {
                stringResource(R.string.feed_empty_search_title, query.trim())
            },
        body = stringResource(if (filtered) R.string.feed_filtered_empty_body else R.string.feed_empty_search_body),
        icon = Icons.Filled.Search,
        ctaLabel = stringResource(if (filtered) R.string.feed_filtered_empty_cta else R.string.feed_empty_search_cta),
        onCta = if (filtered) onClearFilters else onClearSearch,
        illustration = if (scenes) ({ DetectiveSearch(Modifier.widthIn(max = SCENE_MAX_WIDTH)) }) else null,
    )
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
        Modifier.fillMaxWidth().padding(horizontal = DesignTokens.Spacing.screen, vertical = DesignTokens.Spacing.s),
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
private const val CONTENT_DAY = "day"
private const val CONTENT_STORY = "story"
private const val RESTORE_TIMEOUT_MS = 10_000L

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
