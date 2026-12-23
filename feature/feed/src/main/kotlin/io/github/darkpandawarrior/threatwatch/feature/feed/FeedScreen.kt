/*
 * Copyright 2022, 2023 The Android Open Source Project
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

// The search bar and pull to refresh wiring is adapted from androidx-material3-samples/.../samples/SearchBarSamples.kt
// (`SimpleSearchBarSample`) and PullToRefreshSamples.kt, changes: the input field is bound to a `TextFieldState` that
// feeds the ViewModel; results are the paged feed; expressive refresh indicator.

package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalConfiguration
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ActiveFilterRow
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.CollapsibleHeader
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.FilterButton
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.motionEffectsSpring
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.motionSpatialSpring
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FeedFiltersCodec
import kotlinx.coroutines.delay
import java.time.LocalDate
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.res.pluralStringResource
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.BugHunt
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.DetectiveSearch
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.LocalFullSceneBusy
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.runtime.getValue
import java.time.Duration
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.produceState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.State
import androidx.compose.material3.ElevatedAssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.AssistChip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.graphicsLayer
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.Arrivals
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.ProvideMotionClock
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.RadarSweep
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.WakeMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.slideInOnArrival
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ChipOption
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.EmptyState
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionChipRow
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.LeadStory
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StoryRow
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StoryCardSkeleton
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.ExpressiveLoadingIndicator
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.ExpressivePullToRefreshIndicator
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.SharedScopes
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.staggeredEnter
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.ScreenState
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.ScreenStateContent
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.isOffline
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.userMessage
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThreatColors
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.LiveState
import io.github.darkpandawarrior.threatwatch.core.domain.RelativeTime
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Watch
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard as StoryCardModel
import io.github.darkpandawarrior.threatwatch.core.model.toDataError
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Hilt entry point of the feed. [onOpenStory] gets the card so the detail can show its title at once. */
@Composable
fun FeedDestination(
    onOpenStory: (StoryCardModel) -> Unit,
    modifier: Modifier = Modifier,
    scopes: SharedScopes? = null,
    onOpenSettings: (() -> Unit)? = null,
    searchRequested: Boolean = false,
    onSearchRequestHandled: () -> Unit = {},
    onWatch: (Watch) -> Unit = {},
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
        onWatch = onWatch,
        live = viewModel.live.collectAsStateWithLifecycle().value,
        newCount = viewModel.newCount.collectAsStateWithLifecycle().value,
        onShowNew = viewModel::onShowNew,
        asked = viewModel.asked.collectAsStateWithLifecycle().value,
        nextAlertAt = viewModel.nextAlertAt.collectAsStateWithLifecycle().value,
        loadedAt = viewModel.loadedAt.collectAsStateWithLifecycle().value,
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
    onWatch: (Watch) -> Unit = {},
    live: LiveState = LiveState(),
    newCount: Int = 0,
    onShowNew: () -> Unit = {},
    asked: FeedQuery? = null,
    nextAlertAt: Instant? = null,
    loadedAt: Instant? = null,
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

    val short = isShortWindow()
    val header = rememberSaveable(saver = HeaderCollapse.Saver) { HeaderCollapse() }

    // A list the reader asks for starts at its top. What the lists show is saved, so coming back to the same
    // one (from a story, a rotation, a death of the process) is no change and keeps the place.
    val searchListState = rememberLazyListState()
    val wanted = "$selectedSection|${queryText.trim()}|${FeedFiltersCodec.encode(filters)}"
    var shown by rememberSaveable { mutableStateOf(wanted) }
    SideEffect {
        if (shown != wanted) {
            shown = wanted
            listState.requestScrollToItem(0)
            searchListState.requestScrollToItem(0)
            header.fraction = 0f
        }
    }

    val refresh = items.loadState.refresh
    // A reload that failed is made good by a check that has answered since: the plain feed is current again.
    val successAtReload = remember(refresh) { live.lastSuccessAt }
    val madeGood =
        refresh is LoadState.Error && items.itemCount > 0 && live.lastSuccessAt != successAtReload &&
            selectedSection == null && queryText.isBlank() && filters.isEmpty

    val watch = watchOf(selectedSection, queryText, filters, sections.labels())

    // With no list there is nothing to drag to bring a collapsed header back.
    val nothingToScroll = items.itemCount == 0 && refresh !is LoadState.Loading
    LaunchedEffect(nothingToScroll) { if (nothingToScroll) header.fraction = 0f }
    // Time to full display ends at the first thing worth reading: the stories, or why there are none.
    ReportDrawnWhen { items.itemCount > 0 || items.loadState.refresh !is LoadState.Loading }

    val narrowed = selectedSection != null || queryText.isNotBlank() || !filters.isEmpty
    // Stories of the list on screen, for the dial; rows left over from the query before are none of them.
    val listed =
        if (items.answersAnother(asked)) emptyList() else items.itemSnapshotList.mapNotNull { (it as? FeedRow.Story)?.card }
    val zone = ZoneId.systemDefault()

    Box(modifier.fillMaxSize()) {
        ProvideMotionClock {
            WakeMotion(live.revision)
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    val inputField =
                        @Composable {
                            SearchBarDefaults.InputField(
                                textFieldState = textState,
                                searchBarState = searchBarState,
                                onSearch = { scope.launch { searchBarState.animateToCollapsed() } },
                                placeholder = { SearchHint() },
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
                    val searchRow: @Composable (Modifier) -> Unit = { place ->
                        Row(
                            place.padding(start = DesignTokens.Spacing.screen, end = DesignTokens.Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SearchBar(state = searchBarState, inputField = inputField, modifier = Modifier.weight(1f))
                            FilterButton(filters.activeCount, onClick = { showFilters = true })
                            FeedHelpButton()
                        }
                    }
                    val narrowing: @Composable () -> Unit = {
                        SectionsRow(sections, selectedSection, onSectionSelected, onRetrySections)
                        ActiveFilters(filters, onFiltersChange, sections.labels())
                        CannotWatchLine(watch, filters)
                    }
                    // In a short window the search box and the chips scroll away with the header, or the stories get no room.
                    val bar: @Composable ((() -> Unit)?) -> Unit = { settings ->
                        val settled = if (madeGood) LoadState.NotLoading(endOfPaginationReached = false) else refresh
                        FeedHeader(
                            settled,
                            items.itemCount > 0 && !items.answersAnother(asked),
                            offlineSince,
                            live,
                            total,
                            settings,
                            now,
                            narrowed,
                            loadedAt,
                            collapsed = if (short) null else ({ header.fraction }),
                        )
                    }
                    if (short) {
                        CollapsingHeader(header) {
                            // Sideways there is width to spare and no height, so the title and the search box share a
                            // row. Judged by this pane, not the window: beside a story the list has only part of it.
                            BoxWithConstraints {
                                if (maxWidth >= SHARED_ROW_FROM) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.weight(1f)) { bar(null) }
                                        searchRow(Modifier.weight(1f))
                                        onOpenSettings?.let { SettingsButton(it) }
                                    }
                                } else {
                                    Column {
                                        bar(onOpenSettings)
                                        searchRow(Modifier.fillMaxWidth())
                                    }
                                }
                            }
                            narrowing()
                        }
                    } else {
                        bar(onOpenSettings)
                        CollapsingHeader(header) {
                            // Each query asked for starts its own dial, so another list pings nothing. The words typed run
                            // ahead of the query, and a dial started on them would first hold the old results.
                            key(asked) {
                                FeedDial(listed, nextAlertAt, now, zone, offline = offlineSince != null) { picked ->
                                    scope.launch { listState.showStory(items.itemSnapshotList, picked, animate = !reduced) }
                                }
                            }
                        }
                        searchRow(Modifier.fillMaxWidth())
                        narrowing()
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
                            listState = searchListState,
                            onClearSearch = { textState.clearText() },
                            onClearFilters = { onFiltersChange(FeedFilters()) },
                            onToggleDay = onToggleDay,
                            onOpenStory = onOpenStory,
                            scopes = null,
                            showScenes = true,
                            now = now,
                            asked = asked,
                            lead = !narrowed,
                            signedOut = live.signedOut,
                        )
                    }
                    Box(Modifier.weight(1f)) {
                        FeedBody(items, header.connection, onRetrySections = onRetrySections, modifier = Modifier.fillMaxSize()) {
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
                                showScenes = !searchExpanded,
                                now = now,
                                bottomSpace = if (watch?.seed != null) WATCH_CLEARANCE else DesignTokens.Spacing.screen,
                                errorMadeGood = madeGood,
                                asked = asked,
                                lead = !narrowed,
                                signedOut = live.signedOut,
                            )
                        }
                        NewStories(
                            count = newCount,
                            listState = listState,
                            covered = searchExpanded,
                            onShow = onShowNew,
                            onTop = {
                                header.fraction = 0f
                                scope.launch { if (reduced) listState.scrollToItem(0) else listState.animateScrollToItem(0) }
                            },
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                    }
                }
                FeedFabs(
                    listState = listState,
                    watch = watch,
                    onWatch = onWatch,
                    onTop = {
                        header.fraction = 0f
                        scope.launch { if (reduced) listState.scrollToItem(0) else listState.animateScrollToItem(0) }
                    },
                    modifier = Modifier.align(Alignment.BottomEnd),
                )
            }
        }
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

/**
 * One line even at large font sizes, so the box does not grow and push the list down. Words that do not fit are made
 * smaller, but never smaller than the chips under the box: then fewer words are shown instead.
 */
@Composable
private fun SearchHint() {
    // Tried again when the window or the text size changes.
    var short by remember(LocalWindowInfo.current.containerSize, LocalDensity.current) { mutableStateOf(false) }
    Text(
        stringResource(if (short) R.string.feed_search_hint_short else R.string.feed_search_hint),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = MaterialTheme.typography.labelLarge.fontSize, maxFontSize = MaterialTheme.typography.bodyLarge.fontSize),
        onTextLayout = { if (it.isLineEllipsized(0)) short = true },
    )
}

/** The filters that are on, each removable, with one tap to drop them all. Takes no space when there are none. */
@Composable
internal fun ActiveFilters(
    filters: FeedFilters,
    onFiltersChange: (FeedFilters) -> Unit,
    labels: Map<String, String>,
) {
    val active = activeFilters(filters, labels)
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
 * The feed's name, how current the list is, when that was last checked and how many stories it holds. One height
 * whatever the status: at large text the time gets a line of its own, which is there even while it is empty.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedHeader(
    refresh: LoadState,
    hasItems: Boolean,
    offlineSince: Instant?,
    live: LiveState,
    total: Int?,
    onOpenSettings: (() -> Unit)?,
    now: () -> Instant,
    narrowed: Boolean,
    loadedAt: Instant?,
    collapsed: (() -> Float)?,
) {
    // Read here and nowhere above, so a tick redraws the header alone.
    val at by rememberEverySecond(now)
    var kept by remember { mutableStateOf<HeroStatus>(HeroStatus.Live) }
    val status = heroStatus(refresh, hasItems, offlineSince, live, at, previous = kept, narrowed = narrowed, loadedAt = loadedAt)
    SideEffect { kept = status }
    // Only beside a list a check can speak for: a saved copy says when it is from, and a list not there has no time.
    val checked = live.lastSuccessAt?.takeIf { status == HeroStatus.Live || status == HeroStatus.NotUpdated }?.let { checkedLabel(Duration.between(it, at)) }
    val ownLine = LocalDensity.current.fontScale > CHECKED_OWN_LINE_SCALE
    // A box, not a row: the button takes width from the title only, so the status and count keep the whole line.
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = HEADER_HEIGHT)
            .padding(start = DesignTokens.Spacing.screen, end = DesignTokens.Spacing.xs, top = DesignTokens.Spacing.xs, bottom = DesignTokens.Spacing.xs),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.feed_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(end = if (collapsed == null) HEADER_BUTTON_ROOM else HEADER_BUTTON_ROOM + MINI_SWEEP).semantics { heading() },
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
                Text(
                    statusLabel(status, today = at.atZone(ZoneId.systemDefault()).toLocalDate()),
                    style = MaterialTheme.typography.labelMedium,
                    color =
                        when (status) {
                            HeroStatus.Live -> MaterialTheme.colorScheme.primary
                            is HeroStatus.Saved, HeroStatus.NotUpdated -> ThreatColors.warning
                            HeroStatus.Loading, HeroStatus.NotConnected, HeroStatus.NotLoaded, HeroStatus.SignedOut, is HeroStatus.Loaded -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                )
                if (checked != null && !ownLine) CheckedText(checked)
                if (total != null && status.showsCount) {
                    Text(
                        pluralStringResource(R.plurals.feed_story_count, total, total),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (ownLine) CheckedText(checked.orEmpty())
        }
        // With the dial scrolled away, a small sweep in the bar says the watch is still on.
        if (collapsed != null) {
            RadarSweep(
                emptyList(),
                description = null,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = HEADER_BUTTON_ROOM, top = DesignTokens.Spacing.s)
                        .size(MINI_SWEEP)
                        .graphicsLayer { alpha = collapsed() },
            )
        }
        if (onOpenSettings != null) SettingsButton(onOpenSettings, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun SettingsButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.feed_settings))
    }
}

@Composable
private fun statusLabel(
    status: HeroStatus,
    today: LocalDate,
): String =
    when (status) {
        HeroStatus.Loading -> stringResource(R.string.feed_status_loading)
        HeroStatus.Live -> stringResource(R.string.feed_live)
        is HeroStatus.Saved -> stringResource(R.string.feed_status_saved, rememberClockTime(status.at, today))
        HeroStatus.NotUpdated -> stringResource(R.string.feed_status_not_updated)
        HeroStatus.NotConnected -> stringResource(R.string.feed_status_not_connected)
        HeroStatus.NotLoaded -> stringResource(R.string.feed_status_not_loaded)
        HeroStatus.SignedOut -> stringResource(R.string.feed_status_signed_out)
        is HeroStatus.Loaded -> stringResource(R.string.feed_status_loaded, rememberClockTime(status.at, today))
    }

@Composable
private fun CheckedText(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
}

/** [now], read again each second while the screen is showing. */
@Composable
private fun rememberEverySecond(now: () -> Instant): State<Instant> {
    val owner = LocalLifecycleOwner.current
    val read by rememberUpdatedState(now)
    return produceState(read(), owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = read()
                delay(TICK_MS)
            }
        }
    }
}

/** "Checked 12 s ago", then whole minutes, then whole hours. */
@Composable
private fun checkedLabel(since: Duration): String {
    val seconds = since.seconds
    return when {
        seconds < 1 -> stringResource(R.string.feed_checked_now)
        seconds < SECONDS_PER_MINUTE -> stringResource(R.string.feed_checked_seconds, seconds.toInt())
        seconds < SECONDS_PER_HOUR -> stringResource(R.string.feed_checked_minutes, (seconds / SECONDS_PER_MINUTE).toInt())
        else -> stringResource(R.string.feed_checked_hours, (seconds / SECONDS_PER_HOUR).toInt())
    }
}

@Composable
private fun SectionsRow(
    sections: SectionsState,
    selected: String?,
    onSelect: (String?) -> Unit,
    onRetry: () -> Unit,
) {
    if (sections is SectionsState.Failed) {
        AssistChip(
            onClick = onRetry,
            label = { Text(stringResource(R.string.feed_sections_failed)) },
            leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null, Modifier.size(AssistChipDefaults.IconSize)) },
            modifier = Modifier.padding(horizontal = DesignTokens.Spacing.screen),
        )
    }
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
internal fun FeedBody(
    items: LazyPagingItems<FeedRow>,
    headerScroll: NestedScrollConnection,
    onRetrySections: () -> Unit,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val pullState = rememberPullToRefreshState()
    var pulling by remember { mutableStateOf(false) }
    // The state the pull started from, to tell the reload's failure from one already there.
    var before by remember { mutableStateOf<LoadState?>(null) }
    // "Refreshing" for the spinner means the user pulled and the reload has not finished, not "any reload"
    // (typing a search also reloads, and must not look like a pull).
    LaunchedEffect(pulling) {
        if (pulling) {
            withTimeoutOrNull(PULL_TIMEOUT_MS) {
                var seenLoading = false
                // A reload that fails fast, as with no network, can be over before it is seen loading. A new
                // failure ends the pull too.
                // ponytail: a success that fast would still wait out the limit; it takes a round trip, so it is not.
                snapshotFlow { items.loadState.refresh }.first { now ->
                    if (now is LoadState.Loading) seenLoading = true
                    now !is LoadState.Loading && (seenLoading || (now is LoadState.Error && now != before))
                }
            }
            pulling = false
        }
    }
    PullToRefreshBox(
        isRefreshing = pulling,
        onRefresh = {
            before = items.loadState.refresh
            pulling = true
            items.refresh()
            onRetrySections()
        },
        modifier = modifier,
        state = pullState,
        indicator = { ExpressivePullToRefreshIndicator(pullState, pulling, Modifier.align(Alignment.TopCenter)) },
    ) {
        // Inside the pull box on purpose: a drag at the top then reopens the header first and pulls only after that.
        Box(Modifier.nestedScroll(headerScroll)) { content() }
    }
}

/** Maps the paging load states onto the shared [ScreenState] host, then draws the list. */
@Composable
internal fun StoryList(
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
    showScenes: Boolean,
    now: () -> Instant,
    bottomSpace: Dp = DesignTokens.Spacing.screen,
    errorMadeGood: Boolean = false,
    asked: FeedQuery? = null,
    lead: Boolean = false,
    signedOut: Boolean = false,
) {
    // One full scene per screen: none while the splash sketch is up, and the hidden list behind an open search stays
    // plain. A short window has no room for one.
    val short = isShortWindow()
    val scenes = showScenes && !short && !LocalFullSceneBusy.current
    val refresh = items.loadState.refresh
    val refreshError = (refresh as? LoadState.Error)?.error?.toDataError()
    val refreshErrorText = refreshError?.userMessage()
    // A failed refresh with a saved copy on screen is the offline case: its own banner, not the generic one.
    val offlineNotice = offlineSince?.let { stringResource(R.string.feed_offline_banner, rememberClockTime(it, rememberToday(now))) }
    val restoring = restoringScroll(items, listState)
    val stale = items.answersAnother(asked)
    val state: ScreenState<Unit> =
        when {
            // The rows of the query before are no answer to this one.
            stale && refreshError == null -> ScreenState.Loading
            restoring -> ScreenState.Loading
            !stale && items.itemCount > 0 ->
                ScreenState.Content(
                    Unit,
                    isStale = refresh is LoadState.Loading,
                    partialError = refreshErrorText?.takeIf { offlineNotice == null && !errorMadeGood }?.let { stringResource(R.string.feed_refresh_error) },
                    offlineNotice = offlineNotice,
                )
            refresh is LoadState.Loading -> ScreenState.Loading
            refreshError != null -> if (refreshError.isOffline()) ScreenState.NoNetwork else ScreenState.Error(refreshErrorText.orEmpty())
            else -> ScreenState.Empty
        }
    val newest = items.itemSnapshotList.firstOrNull { it is FeedRow.Story }?.key
    FollowTheTop(newest, listState)
    // What the list looks like goes by the query its rows answer: the typed text runs ahead of them. Kept, because a
    // reload in the middle of a long day has no heading for a moment, and that is not another query.
    val known = remember { arrayOfNulls<FeedQuery>(1) }
    items.answered()?.let { known[0] = it }
    val answered = known[0]
    val leads = answered?.let { it.sectionKey == null && it.text.isBlank() && it.filters.isEmpty } ?: lead
    // Stories that landed while this list was up slide in. Another query is another list, with nothing new in it.
    val arrivals = remember(asked, filtered, query) { Arrivals() }
    val played = remember(arrivals) { mutableStateMapOf<String, Unit>() }
    val arrived =
        remember(arrivals, newest, stale) {
            if (stale) emptySet() else arrivals.next(items.itemSnapshotList.mapNotNull { row -> (row as? FeedRow.Story)?.card?.let { it.activityKey to it.publishedAt } })
        }
    // Ages are counted from when the list last changed at its head.
    val at = remember(refresh, newest) { now() }
    val today = remember(at) { at.atZone(ZoneId.systemDefault()).toLocalDate() }
    // Why there is no list scrolls in every window, so that it can be pulled to refresh, which also collapses
    // the header. It has the room there is, or the height it needs when that is more.
    val message = state is ScreenState.Empty || state is ScreenState.Error || state is ScreenState.NoNetwork
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // A message grows with the text size, though only its words do.
        val needed = STATE_MIN_HEIGHT * (1 + LocalDensity.current.fontScale) / 2
        val stateModifier =
            if (message) {
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).height(maxOf(maxHeight, needed))
            } else {
                Modifier.fillMaxSize()
            }
        ScreenStateContent(
            state = state,
            modifier = stateModifier,
            onRetry = items::refresh,
            // Paging back to a saved position is brief and silent, so no scene flashes past.
            loading = { LoadingSkeleton(scenes && !restoring) },
            empty = { NoStories(query, filtered, scenes, signedOut, onClearSearch, onClearFilters) },
        ) {
            // Another query is another list: its rows are placed afresh, not flown across from the old ones.
            key(answered) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = listState,
                    // Nothing above the first row: a pinned day heading would let cards show through the gap.
                    contentPadding = PaddingValues(bottom = bottomSpace),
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
                                val place =
                                    Modifier
                                        .testTag("feed-story")
                                        .animateItem(motionEffectsSpring(), motionSpatialSpring(), motionEffectsSpring())
                                        .slideInOnArrival(story.activityKey in arrived && story.activityKey !in played) { played[story.activityKey] = Unit }
                                // The newest story of the whole feed is the one under the first day heading.
                                // A short window shows it as a row like the rest, so that a whole story fits.
                                if (leads && index == 1 && !short) {
                                    LeadStory(
                                        activityKey = story.activityKey,
                                        title = story.title,
                                        atAGlance = story.atAGlance,
                                        sectionLabel = story.sectionLabel,
                                        publishedLabel = RelativeTime.ago(at, story.publishedAt),
                                        readTimeMinutes = story.readTimeMinutes,
                                        onClick = { onOpenStory(story) },
                                        scopes = scopes,
                                        modifier =
                                            place
                                                .padding(horizontal = DesignTokens.Spacing.screen, vertical = DesignTokens.Spacing.xs)
                                                .staggeredEnter(index),
                                    )
                                } else {
                                    StoryRow(
                                        activityKey = story.activityKey,
                                        title = story.title,
                                        sectionLabel = story.sectionLabel,
                                        publishedLabel = RelativeTime.ago(at, story.publishedAt),
                                        onClick = { onOpenStory(story) },
                                        scopes = scopes,
                                        modifier = place.staggeredEnter(index),
                                    )
                                }
                            }
                        }
                    }
                    for (index in rows.indices) {
                        val row = rows[index] as? FeedRow.Day ?: continue
                        storiesUpTo(index)
                        stickyHeader(key = row.key, contentType = CONTENT_DAY) {
                            // Only for a folded day, whose heading is all there is to read. A pinned heading is composed far
                            // above the reader, and reading it there would reload the list around the heading.
                            if (rows.getOrNull(index + 1) !is FeedRow.Story) touch(index)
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
}

/** True while the rows on screen still answer the query before [asked]. */
internal fun LazyPagingItems<FeedRow>.answersAnother(asked: FeedQuery?): Boolean {
    val shown = answered()
    return asked != null && shown != null && shown != asked
}

/** The query the rows on screen answer, carried by the first day heading. */
private fun LazyPagingItems<FeedRow>.answered(): FeedQuery? = (itemSnapshotList.firstOrNull() as? FeedRow.Day)?.query

/** A reader at the top stays at the top when a newer story, or a new day, lands above what was first. */
@Composable
private fun FollowTheTop(
    newest: String?,
    listState: LazyListState,
) {
    val last = remember { arrayOf(newest) }
    SideEffect {
        if (newest == null || newest == last[0]) return@SideEffect
        if (last[0] != null && listState.isAtTop()) listState.requestScrollToItem(0)
        last[0] = newest
    }
}

private fun LazyListState.isAtTop(): Boolean = firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0

/**
 * Brings the story [key] to the top of the list, just under where its day's heading pins. [rows] are the list's items
 * in order. A story that has left the list is left alone.
 */
private suspend fun LazyListState.showStory(
    rows: List<FeedRow?>,
    key: String,
    animate: Boolean,
) {
    val index = rows.indexOfFirst { it?.key == key }
    if (index < 0) return
    val heading = layoutInfo.visibleItemsInfo.firstOrNull { it.contentType == CONTENT_DAY }?.size ?: 0
    if (animate) animateScrollToItem(index, -heading) else scrollToItem(index, -heading)
}

/**
 * What to do with stories the live check found. A reader at the top gets them straight away. Further down nothing
 * moves: a chip offers them and leads back up. Screen readers hear how many, once, politely.
 */
@Composable
private fun NewStories(
    count: Int,
    listState: LazyListState,
    covered: Boolean,
    onShow: () -> Unit,
    onTop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val atTop by remember(listState) { derivedStateOf { listState.isAtTop() } }
    val text = if (count > 0) pluralStringResource(R.plurals.feed_new_stories, count, count) else ""
    var said by remember { mutableStateOf("") }
    LaunchedEffect(text) {
        if (text.isEmpty()) delay(ANNOUNCEMENT_MS)
        said = text
    }
    LaunchedEffect(count, atTop, covered) { if (count > 0 && atTop && !covered) onShow() }
    // Something for the announcement to sit on; it draws nothing.
    Box(
        modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = said
        },
    )
    if (count > 0 && !atTop) {
        ElevatedAssistChip(
            onClick = onTop,
            label = { Text(text) },
            leadingIcon = { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = null, Modifier.size(AssistChipDefaults.IconSize)) },
            modifier = modifier.padding(top = DesignTokens.Spacing.s),
        )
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
    // A list sent back to its top while this waits has no place left to restore.
    val restoring = items.itemCount in 1..target && listState.firstVisibleItemIndex > 0 && append !is LoadState.Error && !append.endOfPaginationReached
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
    signedOut: Boolean,
    onClearSearch: () -> Unit,
    onClearFilters: () -> Unit,
) {
    // Nothing is loaded or kept after sign-out, so an empty list says nothing about what has been published.
    if (signedOut) {
        EmptyState(stringResource(R.string.feed_signed_out_title), body = stringResource(R.string.feed_signed_out_body), icon = Icons.Filled.Search)
        return
    }
    if (query.isBlank() && !filtered) {
        EmptyState(stringResource(R.string.feed_empty_title), body = stringResource(R.string.feed_empty_body), icon = Icons.Filled.Search)
        return
    }
    // The message and its button can be taller than the room under the header (large text, a long search).
    // Then it scrolls, which also collapses the header; otherwise it sits in the middle of the room.
    BoxWithConstraints {
        EmptyState(
            modifier = Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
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
            illustration = if (scenes && LocalDensity.current.fontScale <= SCENE_FONT_SCALE) ({ DetectiveSearch(Modifier.widthIn(max = SCENE_MAX_WIDTH)) }) else null,
        )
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

private val HEADER_HEIGHT = 56.dp
private val HEADER_BUTTON_ROOM = 48.dp
private val MINI_SWEEP = 32.dp

/** Under this window height (a phone on its side, half a split screen) the whole top of the feed scrolls away. */
private val SHORT_WINDOW = 600.dp
private val STATE_MIN_HEIGHT = 240.dp

/** A short list at least this wide puts the title and the search box on one row; narrower, each takes its own. */
private val SHARED_ROW_FROM = 600.dp
private const val CONTENT_DAY = "day"
private const val CONTENT_STORY = "story"
private const val RESTORE_TIMEOUT_MS = 10_000L

private val SCENE_MAX_WIDTH = 360.dp

/** Above this text size an empty list draws no scene, so its message and button have the room. */
private const val SCENE_FONT_SCALE = 1.5f
private const val SKELETON_COUNT = 4
private const val SKELETON_WITH_SCENE = 2
private const val PULL_TIMEOUT_MS = 20_000L
private const val TICK_MS = 1_000L
private const val CHECKED_OWN_LINE_SCALE = 1.15f

/** How long the last announcement stays, so the same count later is read out again. */
private const val ANNOUNCEMENT_MS = 3_000L
private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3_600L

/** Room for two things side by side: a phone on its side, not half a split screen. */
@Composable
private fun isShortWindow(): Boolean = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < SHORT_WINDOW

/**
 * The time alone for a moment of [today], "2:05 PM"; the date too for any other day, or yesterday's saved copy
 * reads like today's. In the user's locale and the phone's zone.
 */
@Composable
internal fun rememberClockTime(
    at: Instant,
    today: LocalDate,
): String {
    val locale = LocalConfiguration.current.locales[0]
    val zone = ZoneId.systemDefault()
    return remember(at, today, locale, zone) {
        val formatter =
            if (at.atZone(zone).toLocalDate() == today) {
                DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
            } else {
                DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            }
        formatter.withLocale(locale).withZone(zone).format(at)
    }
}

/** Today in the phone's zone, so a screen left open over midnight notices. Its reader redraws when the day changes. */
@Composable
internal fun rememberToday(now: () -> Instant): LocalDate {
    val at = rememberEverySecond(now)
    val today = remember(at) { derivedStateOf { at.value.atZone(ZoneId.systemDefault()).toLocalDate() } }
    return today.value
}
