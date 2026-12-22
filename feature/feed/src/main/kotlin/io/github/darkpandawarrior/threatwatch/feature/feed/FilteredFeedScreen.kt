package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.FilterButton
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Watch
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

/**
 * The destination of [FilteredFeedRoute]: the stories one set of filters matches, over whatever asked for them.
 * [onUnreadableFilters] is told when the route's filters cannot be read, which is a bug; the screen then goes back.
 * [showWatch] is false over the subscription editor, where watching would open a second editor on the first.
 */
@Composable
fun FilteredFeedDestination(
    onBack: () -> Unit,
    onOpenStory: (StoryCard) -> Unit,
    onWatch: (Watch) -> Unit,
    modifier: Modifier = Modifier,
    onUnreadableFilters: () -> Unit = {},
    viewModel: FeedViewModel = hiltViewModel(),
    now: () -> Instant = Instant::now,
    showWatch: Boolean = true,
) {
    if (viewModel.unreadableRoute) {
        LaunchedEffect(Unit) {
            onUnreadableFilters()
            onBack()
        }
        return
    }
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val total by viewModel.total.collectAsStateWithLifecycle()
    val sections by viewModel.sections.collectAsStateWithLifecycle()
    val collapsedDays by viewModel.collapsedDays.collectAsStateWithLifecycle()
    val pickerField by viewModel.pickerField.collectAsStateWithLifecycle()
    val pickerQuery by viewModel.pickerQuery.collectAsStateWithLifecycle()
    val pickerOptions = if (pickerField != null) viewModel.pickerOptions.collectAsStateWithLifecycle().value else PickerState.Loading
    FilteredFeedScreen(
        items = viewModel.feed.collectAsLazyPagingItems(),
        filters = filters,
        total = total,
        sections = sections,
        onFiltersChange = viewModel::onFiltersChange,
        onRetrySections = viewModel::loadSections,
        onBack = onBack,
        onOpenStory = onOpenStory,
        onWatch = onWatch,
        modifier = modifier,
        collapsedDays = collapsedDays,
        onToggleDay = viewModel::onToggleDay,
        picker = PickerUi(pickerField, pickerQuery, pickerOptions),
        onPicker = viewModel::onPicker,
        now = now,
        showWatch = showWatch,
        asked = viewModel.asked.collectAsStateWithLifecycle().value,
        loadedAt = viewModel.loadedAt.collectAsStateWithLifecycle().value,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FilteredFeedScreen(
    items: LazyPagingItems<FeedRow>,
    filters: FeedFilters,
    total: Int?,
    sections: SectionsState,
    onFiltersChange: (FeedFilters) -> Unit,
    onRetrySections: () -> Unit,
    onBack: () -> Unit,
    onOpenStory: (StoryCard) -> Unit,
    onWatch: (Watch) -> Unit,
    modifier: Modifier = Modifier,
    collapsedDays: Set<LocalDate> = emptySet(),
    onToggleDay: (LocalDate) -> Unit = {},
    picker: PickerUi = PickerUi(),
    onPicker: (PickerEvent) -> Unit = {},
    now: () -> Instant = Instant::now,
    showWatch: Boolean = true,
    asked: FeedQuery? = null,
    loadedAt: Instant? = null,
) {
    var showFilters by rememberSaveable { mutableStateOf(false) }
    val reduced = LocalReducedMotion.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // With nothing left to filter by this would be the whole feed, so it goes back. An open sheet may be between
    // one choice and the next, so it waits for the sheet to close.
    val nothingLeft = filters.isEmpty && !showFilters && picker.field == null
    LaunchedEffect(nothingLeft) { if (nothingLeft) onBack() }

    val labels = sections.labels()
    val watch = if (showWatch) watchOf(section = null, text = "", filters = filters, labels = labels) else null

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            val loaded = loadedAt?.let { stringResource(R.string.feed_status_loaded, rememberClockTime(it, rememberToday(now))) }
            FilteredTopBar(filteredTitle(filters, labels), total, loaded, filters.activeCount, onBack, onFilter = { showFilters = true })
            ActiveFilters(filters, onFiltersChange, labels)
            CannotWatchLine(watch, filters)
            FeedBody(
                items,
                // No collapsing header here, so nothing takes part in the list's scrolling.
                headerScroll = NoScrollPartner,
                onRetrySections = onRetrySections,
                modifier = Modifier.weight(1f),
            ) {
                StoryList(
                    items = items,
                    query = "",
                    filtered = true,
                    collapsedDays = collapsedDays,
                    offlineSince = null,
                    listState = listState,
                    onClearSearch = {},
                    onClearFilters = { onFiltersChange(FeedFilters()) },
                    onToggleDay = onToggleDay,
                    onOpenStory = onOpenStory,
                    // The list underneath may show the same stories, and two owners of one shared key is an error.
                    scopes = null,
                    showScenes = true,
                    now = now,
                    bottomSpace = if (watch?.seed != null) WATCH_CLEARANCE else DesignTokens.Spacing.screen,
                    asked = asked,
                )
            }
        }
        FeedFabs(
            listState = listState,
            watch = watch,
            onWatch = onWatch,
            onTop = { scope.launch { if (reduced) listState.scrollToItem(0) else listState.animateScrollToItem(0) } },
            modifier = Modifier.align(Alignment.BottomEnd),
        )
    }
    if (showFilters) {
        FeedFilterSheet(
            filters = filters,
            matches = total.takeIf { !filters.isEmpty && items.loadState.refresh is LoadState.NotLoading },
            onFiltersChange = onFiltersChange,
            picker = picker,
            onPicker = onPicker,
            onDismiss = { showFilters = false },
        )
    }
}

/** The one value the list is about, or a general title when there are several or the value has no name yet. */
@Composable
private fun filteredTitle(
    filters: FeedFilters,
    labels: Map<String, String>,
): String {
    val values =
        FilterField.entries.flatMap { field -> filters.entities[field].map { field to it } } +
            filters.cves.map { null to it }
    val only = values.singleOrNull()
    val name = only?.let { (field, value) -> if (field == FilterField.Categories) labels[value] else value }
    return name ?: stringResource(R.string.feed_filtered_title)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilteredTopBar(
    title: String,
    total: Int?,
    loaded: String?,
    activeFilters: Int,
    onBack: () -> Unit,
    onFilter: () -> Unit,
) {
    val density = LocalDensity.current
    // At large font sizes a long name takes a second line, and the bar grows to hold it and the count.
    val titleLines = if (density.fontScale > LARGE_TEXT) 2 else 1
    val textHeight: Dp =
        with(density) {
            MaterialTheme.typography.titleLarge.lineHeight.toDp() * titleLines + MaterialTheme.typography.labelMedium.lineHeight.toDp() * 2
        }
    TopAppBar(
        title = {
            Column(Modifier.padding(vertical = DesignTokens.Spacing.s)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = titleLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                if (total != null) {
                    Text(
                        pluralStringResource(R.plurals.feed_story_count, total, total),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                if (loaded != null) {
                    Text(loaded, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        },
        navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.feed_back)) }
        },
        actions = { FilterButton(activeFilters, onClick = onFilter) },
        expandedHeight = maxOf(TopAppBarDefaults.TopAppBarExpandedHeight, textHeight + DesignTokens.Spacing.l),
    )
}

private val NoScrollPartner = object : NestedScrollConnection {}

private const val LARGE_TEXT = 1.3f
