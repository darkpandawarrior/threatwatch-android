package io.github.darkpandawarrior.threatwatch.feature.alerts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpIconButton
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpItem
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.CollapsibleHeader
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.EmptyState
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ExportButton
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ExportHost
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.LeadStory
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SkeletonBlock
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StoryCardSkeleton
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StoryRow
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.SharedScopes
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.staggeredEnter
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.AlarmBell
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.ScreenState
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.ScreenStateContent
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.isOffline
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.userMessage
import io.github.darkpandawarrior.threatwatch.core.domain.RelativeTime
import io.github.darkpandawarrior.threatwatch.core.domain.insight.alertTiming
import io.github.darkpandawarrior.threatwatch.core.domain.insight.readingTime
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import java.text.NumberFormat
import java.time.ZoneId

/**
 * The screen a push lands on: one window of one subscription, with the stories it found. [onOpenStory] is how
 * a story opens, because features never depend on each other (`:app` maps it to the story route).
 */
@Composable
fun AlertsDestination(
    onBack: () -> Unit,
    onOpenStory: (subscriptionId: String, story: StoryCard) -> Unit,
    modifier: Modifier = Modifier,
    scopes: SharedScopes? = null,
    onOpenSubscription: (String) -> Unit = {},
    onOpenSubscriptions: () -> Unit = {},
    viewModel: AlertsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val title by viewModel.subscriptionName.collectAsStateWithLifecycle()
    val collapsed by viewModel.collapsed.collectAsStateWithLifecycle()
    AlertsScreen(
        state = state,
        windowId = viewModel.windowId,
        onBack = onBack,
        onRetry = viewModel::retry,
        onOpenStory = { onOpenStory(viewModel.subscriptionId, it) },
        modifier = modifier,
        scopes = scopes,
        title = title,
        collapsed = collapsed,
        onExpandedChange = viewModel::onExpandedChange,
        onOpenSubscription = { onOpenSubscription(viewModel.subscriptionId) },
        onOpenSubscriptions = onOpenSubscriptions,
        onExport = viewModel::openExport,
    )
    val export by viewModel.exportState.collectAsStateWithLifecycle()
    ExportHost(export, onSave = viewModel::saveExport, onDismiss = viewModel::dismissExport)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertsScreen(
    state: AlertsState,
    windowId: String,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOpenStory: (StoryCard) -> Unit,
    modifier: Modifier = Modifier,
    scopes: SharedScopes? = null,
    zone: ZoneId = ZoneId.systemDefault(),
    title: String? = null,
    collapsed: List<String> = emptyList(),
    onExpandedChange: (String, Boolean) -> Unit = { _, _ -> },
    onOpenSubscription: () -> Unit = {},
    onOpenSubscriptions: () -> Unit = {},
    onExport: (() -> Unit)? = null,
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        title ?: stringResource(R.string.alerts_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.alerts_back)) } },
                actions = {
                    if (onExport != null && state is AlertsState.Loaded && state.shown > 0) ExportButton(onExport)
                    HelpIconButton(
                        title = stringResource(R.string.alerts_title),
                        items =
                            listOf(
                                HelpItem(stringResource(R.string.alerts_help_stories_heading), stringResource(R.string.alerts_help_stories_body)),
                                HelpItem(stringResource(R.string.alerts_help_reading_heading), stringResource(R.string.alerts_help_reading_body)),
                                HelpItem(stringResource(R.string.alerts_help_pause_heading), stringResource(R.string.alerts_help_pause_body)),
                            ),
                    )
                },
            )
        },
    ) { inner ->
        val screen: ScreenState<AlertsState.Loaded> =
            when (state) {
                AlertsState.Loading -> ScreenState.Loading
                is AlertsState.Failed ->
                    when {
                        state.error == DataError.NotFound -> ScreenState.Empty
                        state.error.isOffline() -> ScreenState.NoNetwork
                        else -> ScreenState.Error(state.error.userMessage())
                    }
                is AlertsState.Loaded -> ScreenState.Content(state)
            }
        ScreenStateContent(
            state = screen,
            modifier = Modifier.padding(inner).fillMaxSize(),
            onRetry = onRetry,
            loading = { AlertsSkeleton() },
            // The only "empty" this screen reaches is a window that no longer exists: no retry, it will not come back.
            empty = {
                EmptyState(
                    title = stringResource(R.string.alerts_gone_title),
                    body = stringResource(R.string.alerts_gone_body),
                    icon = Icons.Filled.Notifications,
                    ctaLabel = stringResource(R.string.alerts_open_subscriptions),
                    onCta = onOpenSubscriptions,
                )
            },
        ) { loaded ->
            AlertsContent(loaded, windowId, zone, onOpenStory, onOpenSubscription, scopes, collapsed, onExpandedChange)
        }
    }
}

@Composable
private fun AlertsContent(
    loaded: AlertsState.Loaded,
    windowId: String,
    zone: ZoneId,
    onOpenStory: (StoryCard) -> Unit,
    onOpenSubscription: () -> Unit,
    scopes: SharedScopes?,
    collapsed: List<String>,
    onExpandedChange: (String, Boolean) -> Unit,
) {
    // One light tap when the alert opens, once per window: not again on rotation or when coming back to the list.
    val haptics = LocalHapticFeedback.current
    var buzzed by rememberSaveable(windowId) { mutableStateOf(false) }
    LaunchedEffect(windowId) {
        if (!buzzed) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            buzzed = true
        }
    }
    val stories = loaded.matches.stories
    // In the order the server first names each category.
    val groups = stories.groupBy { it.sectionLabel }
    // One category needs no heading: its cards say which it is.
    val grouped = groups.size > 1
    LazyColumn(
        Modifier.fillMaxSize(),
        // No side padding: the section headers bring their own, every other item adds it.
        contentPadding = PaddingValues(vertical = DesignTokens.Spacing.screen),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m),
    ) {
        item(key = "header") { AlertHeader(loaded, zone, onOpenSubscription, gutter) }
        if (stories.isEmpty()) {
            item(key = "empty") {
                Column(gutter.fillMaxWidth().padding(DesignTokens.Spacing.xxl), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.alerts_empty_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.alerts_empty_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        var position = 0
        groups.forEach { (label, inGroup) ->
            val open = !grouped || label !in collapsed
            if (grouped) {
                item(key = "section:$label") {
                    CollapsibleHeader(categoryName(label), open, { onExpandedChange(label, it) }, count = inGroup.size)
                }
            }
            if (open) {
                val first = position
                itemsIndexed(inGroup, key = { _, story -> story.activityKey }) { index, story ->
                    val published = RelativeTime.ago(loaded.now, story.publishedAt, zone)
                    // One after another, slow enough to see them arrive.
                    val arriving = Modifier.staggeredEnter(first + index, ARRIVAL_STEP_MS)
                    if (first + index == 0) {
                        LeadStory(
                            activityKey = story.activityKey,
                            title = story.title,
                            atAGlance = story.atAGlance,
                            sectionLabel = story.sectionLabel,
                            publishedLabel = published,
                            readTimeMinutes = story.readTimeMinutes,
                            onClick = { onOpenStory(story) },
                            modifier = arriving.then(gutter),
                            scopes = scopes,
                            showSection = !grouped,
                        )
                    } else {
                        StoryRow(
                            activityKey = story.activityKey,
                            title = story.title,
                            sectionLabel = story.sectionLabel,
                            publishedLabel = published,
                            onClick = { onOpenStory(story) },
                            modifier = arriving,
                            scopes = scopes,
                            showSection = !grouped,
                        )
                    }
                }
                position += inGroup.size
            }
        }
    }
}

@Composable
private fun categoryName(label: String): String = label.ifBlank { stringResource(R.string.alerts_category_other) }

/**
 * The bell and the count side by side (stacked at large text), then what the range was, how late the push went
 * out and how much there is to read. Kept short so the first story starts in the upper half of the screen.
 */
@Composable
private fun AlertHeader(
    loaded: AlertsState.Loaded,
    zone: ZoneId,
    onOpenSubscription: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val window = loaded.matches.window
    val range = formatWindowRange(window.start, window.end, zone)
    val timing = alertTiming(window.end, window.sentAt, loaded.now)
    val reading = readingTime(loaded.matches.stories.map { it.readTimeMinutes }, loaded.total)
    // The bell ringer gives way to large text and a short window, before any words are cut.
    val tall = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } >= SHORT_WINDOW
    val ringer = tall && LocalDensity.current.fontScale < HIDE_FONT_SCALE
    Column(modifier.fillMaxWidth().testTag(HEADER_TAG)) {
        val bell: @Composable () -> Unit = {
            if (ringer) {
                AlarmBell(Modifier.width(BELL_WIDTH).height(BELL_HEIGHT), description = stringResource(R.string.alerts_scene_description), close = true)
            }
        }
        if (LocalDensity.current.fontScale > STACK_FONT_SCALE) {
            bell()
            AlertCount(loaded)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m)) {
                bell()
                AlertCount(loaded)
            }
        }
        val age = timing.age
        Text(
            if (age == null) range else stringResource(R.string.alerts_window_ended, range, RelativeTime.ago(loaded.now, loaded.now - age, zone)),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = DesignTokens.Spacing.xs),
        )
        timing.sentAfter?.let {
            Text(
                stringResource(R.string.alerts_sent_after, sentDelay(it)),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        reading?.let {
            Text(readingSentence(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(
            onClick = onOpenSubscription,
            modifier = Modifier.heightIn(min = 48.dp),
            contentPadding = PaddingValues(),
        ) { Text(stringResource(R.string.alerts_open_subscription)) }
    }
}

@Composable
private fun AlertCount(loaded: AlertsState.Loaded) {
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
            // Shown at once, never counted up to: "1 new stories" is not true on the way to three.
            val total = NumberFormat.getIntegerInstance().format(loaded.total)
            Text(total, style = MaterialTheme.typography.displayMedium, modifier = Modifier.align(Alignment.Bottom).semantics { contentDescription = total })
            Text(
                pluralStringResource(R.plurals.alerts_new_stories, loaded.total),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Bottom).padding(bottom = DesignTokens.Spacing.s),
            )
        }
        if (loaded.isPartial) {
            Text(
                stringResource(R.string.alerts_showing_of, loaded.shown, loaded.total),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AlertsSkeleton() {
    Column(Modifier.fillMaxSize().padding(DesignTokens.Spacing.screen), verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m)) {
        SkeletonBlock(Modifier.fillMaxWidth().height(BELL_HEIGHT))
        SkeletonBlock(Modifier.fillMaxWidth().height(72.dp))
        repeat(3) { StoryCardSkeleton() }
    }
}

private val gutter = Modifier.padding(horizontal = DesignTokens.Spacing.screen)

/** Above this font scale the bell and the count stack. */
private const val STACK_FONT_SCALE = 1.3f
private val BELL_WIDTH = 154.dp
private val BELL_HEIGHT = 88.dp
private val SHORT_WINDOW = 600.dp
private const val HIDE_FONT_SCALE = 2f
private const val ARRIVAL_STEP_MS = 220L
internal const val HEADER_TAG = "alert-header"
