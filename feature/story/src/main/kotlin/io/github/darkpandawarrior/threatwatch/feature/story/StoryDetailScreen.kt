package io.github.darkpandawarrior.threatwatch.feature.story

import android.content.ContextWrapper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.os.bundleOf
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.DEFAULT_ARGS_KEY
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ChipCascade
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ChipOption
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.CollapsibleSection
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ErrorState
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpIconButton
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpItem
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionCard
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionChip
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionIndexBar
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SkeletonBlock
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StatusPill
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.TlpBadge
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.SharedScopes
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.staggeredEnter
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.storySectionKey
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.storySharedBounds
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.storyTitleKey
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.ShushCamera
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.userMessage
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThreatColors
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.security.ExternalLinks
import io.github.darkpandawarrior.threatwatch.core.security.SecureWindow

@Composable
fun StoryDetailDestination(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    scopes: SharedScopes? = null,
    onOpenFiltered: (FeedFilters) -> Unit = {},
    onOpenSubscription: (String) -> Unit = {},
    viewModel: StoryDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val secure by viewModel.secureWindow.collectAsStateWithLifecycle()
    val collapsed by viewModel.collapsed.collectAsStateWithLifecycle()
    SecureWindow(enabled = secure)
    val context = LocalContext.current
    val cannotOpen = stringResource(R.string.detail_open_source_failed)
    StoryDetailScreen(
        key = viewModel.key,
        hintTitle = viewModel.hintTitle,
        hintSection = viewModel.hintSection,
        state = state,
        collapsed = collapsed,
        onCollapsedChange = viewModel::setCollapsed,
        onBack = onBack,
        onRetry = viewModel::load,
        screenProtected = secure,
        onOpenSource = { url -> if (!ExternalLinks.open(context, url)) Toast.makeText(context, cannotOpen, Toast.LENGTH_SHORT).show() },
        modifier = modifier,
        scopes = scopes,
    )
}

/**
 * The story as one pane of a list-detail layout, where there is no route to carry its arguments: the view model is
 * created per story key with the same default arguments a [StoryRoute] would have supplied.
 */
@Composable
fun StoryDetailPane(
    activityKey: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenFiltered: (FeedFilters) -> Unit = {},
) {
    val owner = checkNotNull(LocalViewModelStoreOwner.current) { "no ViewModelStoreOwner" }
    val base = (owner as? HasDefaultViewModelProviderFactory)?.defaultViewModelCreationExtras ?: CreationExtras.Empty
    val extras = MutableCreationExtras(base).apply { this[DEFAULT_ARGS_KEY] = bundleOf(StoryRoute.Args.ACTIVITY_KEY to activityKey) }
    // The store is the host screen's (the models go when it does); the factory is the activity's, which is the Hilt-aware one
    // (a NavBackStackEntry's own default factory cannot build an @HiltViewModel).
    val activity = generateSequence(LocalContext.current) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<ComponentActivity>().first()
    val viewModel: StoryDetailViewModel =
        viewModel(owner, key = "story-pane-$activityKey", factory = activity.defaultViewModelProviderFactory, extras = extras)
    StoryDetailDestination(onBack = onBack, modifier = modifier, onOpenFiltered = onOpenFiltered, viewModel = viewModel)
}

@Composable
fun StoryDetailScreen(
    key: String,
    hintTitle: String?,
    hintSection: String?,
    state: StoryDetailState,
    collapsed: Set<String>,
    onCollapsedChange: (Set<String>) -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOpenSource: (String) -> Unit,
    modifier: Modifier = Modifier,
    scopes: SharedScopes? = null,
    screenProtected: Boolean = false,
) {
    val listState = rememberLazyListState()
    val loaded = (state as? StoryDetailState.Loaded)?.story
    val title = loaded?.title ?: hintTitle.orEmpty()
    val section = loaded?.sectionLabel ?: hintSection.orEmpty()
    val sections = remember(loaded) { loaded?.sections().orEmpty() }
    // Hoisted: a folded section leaves composition, and the strip should come back where it was.
    val indicatorScroll = rememberScrollState()

    val density = LocalDensity.current
    // A section counts as reached, and a jump lands, just below the status bar and the back button.
    val clearance = WindowInsets.statusBars.getTop(density) + with(density) { TOP_BAR_HEIGHT.roundToPx() }
    var jumped by remember(key) { mutableStateOf<StorySection?>(null) }
    var jump by remember(key) { mutableStateOf<Jump?>(null) }
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) { if (dragged) jumped = null }
    val reducedMotion = LocalReducedMotion.current
    LaunchedEffect(jump) {
        jump?.let { listState.jumpTo(it, clearance, animate = !reducedMotion) }
    }
    val current by remember(key, listState, sections, clearance) {
        derivedStateOf {
            val info = listState.layoutInfo
            currentSection(
                tops = info.visibleItemsInfo.mapNotNull { item -> sections.firstOrNull { it.name == item.key }?.let { it to item.offset } },
                line = clearance + with(density) { LINE_SLACK.roundToPx() },
                atStart = !listState.canScrollBackward,
                atEnd = !listState.canScrollForward,
                jumped = jumped,
            )
        }
    }

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                Modifier.fillMaxSize().testTag(STORY_LIST_TAG),
                state = listState,
                contentPadding = PaddingValues(bottom = DesignTokens.Spacing.huge),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m),
            ) {
                item(key = "header") { DetailHeader(key, title, section, loaded, listState, scopes, screenProtected && loaded != null) }
                when (state) {
                    StoryDetailState.Loading -> item(key = "loading") { DetailSkeleton() }
                    is StoryDetailState.Failed ->
                        item(key = "error") {
                            ErrorState(
                                message = state.error.userMessage(),
                                modifier = Modifier.height(380.dp),
                                onRetry = if (state.error == io.github.darkpandawarrior.threatwatch.core.model.DataError.NotFound) null else onRetry,
                            )
                        }
                    is StoryDetailState.Loaded ->
                        storySections(state.story, sections, collapsed, onCollapsedChange, indicatorScroll, onOpenSource)
                }
            }
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = DesignTokens.Spacing.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onBack,
                    colors = IconButtonDefaults.iconButtonColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)),
                ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.detail_back)) }
                HelpIconButton(
                    title = stringResource(R.string.detail_help_title),
                    items =
                        listOf(
                            HelpItem(stringResource(R.string.detail_help_sections_heading), stringResource(R.string.detail_help_sections_body)),
                            HelpItem(stringResource(R.string.detail_help_chips_heading), stringResource(R.string.detail_help_chips_body)),
                            HelpItem(stringResource(R.string.detail_help_tlp_heading), stringResource(R.string.detail_help_tlp_body)),
                        ),
                )
            }
        }
        if (sections.isNotEmpty()) {
            StoryIndexBar(
                sections = sections,
                current = current,
                collapsed = collapsed,
                onCollapsedChange = onCollapsedChange,
                onJump = { target ->
                    val folded = target.name in collapsed
                    if (folded) onCollapsedChange(collapsed - target.name)
                    jumped = target
                    // The header is item 0, so the sections start at 1.
                    jump = Jump(index = sections.indexOf(target) + 1, unfolding = folded)
                },
            )
        }
    }
}

/** One tap on the index bar. Not a data class: tapping the same chip again has to jump again. */
private class Jump(
    val index: Int,
    val unfolding: Boolean,
)

/**
 * Scrolls the item at [jump]'s index to [top] pixels below the top of the list. A list only scrolls as far as its
 * content reaches, so a section that is unfolding is left to finish growing first.
 */
private suspend fun LazyListState.jumpTo(
    jump: Jump,
    top: Int,
    animate: Boolean,
) {
    if (jump.unfolding) {
        var size: Int? = null
        var still = 0
        while (still < SETTLED_FRAMES) {
            withFrameNanos {}
            val now = layoutInfo.visibleItemsInfo.firstOrNull { it.index == jump.index }?.size
            still = if (now == size) still + 1 else 0
            size = now
        }
    }
    if (animate) animateScrollToItem(jump.index, -top) else scrollToItem(jump.index, -top)
}

/** Parallax masthead: the gradient and glow drift at half scroll speed while the title block scrolls normally. */
@Composable
private fun DetailHeader(
    key: String,
    title: String,
    section: String,
    story: Story?,
    listState: LazyListState,
    scopes: SharedScopes?,
    captureBlocked: Boolean,
) {
    // A minimum, not a fixed height: at 200% font the title and chips are taller than 280dp and a fixed box clipped the
    // title away. The top padding keeps them clear of the back button.
    Box(Modifier.fillMaxWidth().heightIn(min = HEADER_HEIGHT)) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    translationY = if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset * 0.5f else 0f
                }.background(
                    Brush.verticalGradient(
                        listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.background),
                    ),
                ),
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .statusBarsPadding()
                .padding(horizontal = DesignTokens.Spacing.screen)
                .padding(top = HEADER_TOP_CLEARANCE, bottom = DesignTokens.Spacing.l),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (section.isNotEmpty()) SectionChip(section, Modifier.storySharedBounds(storySectionKey(key), scopes))
                if (story != null) TlpBadge(story.tlp, glow = true)
                if (story?.isRansomware == true) {
                    StatusPill(stringResource(io.github.darkpandawarrior.threatwatch.core.designsystem.R.string.ds_ransomware), ThreatColors.ransomware)
                }
            }
            if (captureBlocked) CaptureBlockedChip()
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.storySharedBounds(storyTitleKey(key), scopes).semantics { heading() },
            )
        }
    }
}

private fun LazyListScope.storySections(
    story: Story,
    sections: List<StorySection>,
    collapsed: Set<String>,
    onCollapsedChange: (Set<String>) -> Unit,
    indicatorScroll: ScrollState,
    onOpenSource: (String) -> Unit,
) {
    sections.forEachIndexed { index, section ->
        item(key = section.name) {
            val indicators = if (section == StorySection.Indicators) story.indicators() else emptyList()
            val groups = if (section == StorySection.Entities) story.entityGroups() else emptyList()
            val separator = stringResource(R.string.detail_list_separator)
            val summary =
                when (section) {
                    StorySection.Indicators -> indicators.take(SUMMARY_INDICATORS).joinToString(separator) { it.text }
                    StorySection.Entities -> groups.map { stringResource(it.first) }.joinToString(separator)
                    StorySection.Source -> story.source.takeIf { it.isNotBlank() }
                    StorySection.AtAGlance, StorySection.Summary, StorySection.HowItWorks, StorySection.AnalystObservation -> null
                }
            SectionCard(
                modifier = Modifier.padding(horizontal = DesignTokens.Spacing.screen).staggeredEnter(index),
                contentPadding = 0.dp,
            ) {
                CollapsibleSection(
                    title = stringResource(section.title),
                    expanded = section.name !in collapsed,
                    onExpandedChange = { open -> onCollapsedChange(if (open) collapsed - section.name else collapsed + section.name) },
                    count =
                        when (section) {
                            StorySection.Indicators -> indicators.size
                            StorySection.Entities -> groups.sumOf { it.second.size }
                            else -> null
                        },
                    summary = summary,
                ) {
                    val inset =
                        Modifier.padding(
                            start = DesignTokens.Spacing.screen,
                            end = DesignTokens.Spacing.screen,
                            bottom = DesignTokens.Spacing.l,
                        )
                    when (section) {
                        StorySection.Indicators ->
                            Row(
                                Modifier.horizontalScroll(indicatorScroll).then(inset),
                                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
                            ) { indicators.forEach { IndicatorChip(it) } }
                        StorySection.Entities ->
                            Column(inset, verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m)) {
                                groups.forEach { (label, tags) -> ChipCascade(stringResource(label), tags) }
                            }
                        StorySection.Source -> SourceLinks(story, onOpenSource, inset)
                        StorySection.AtAGlance, StorySection.Summary, StorySection.HowItWorks, StorySection.AnalystObservation ->
                            Text(
                                story.prose(section).orEmpty(),
                                inset,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceLinks(
    story: Story,
    onOpenSource: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
        if (story.source.isNotBlank()) {
            Text(
                stringResource(R.string.detail_source_named, story.source),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        story.sourceUrl?.let { url ->
            Button(onClick = { onOpenSource(url) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.detail_open_source)) }
        }
    }
}

/**
 * Pinned under the story, within thumb reach: chips that jump to a section and mark the one being read, and a
 * menu that folds or unfolds them all.
 */
@Composable
private fun StoryIndexBar(
    sections: List<StorySection>,
    current: StorySection?,
    collapsed: Set<String>,
    onCollapsedChange: (Set<String>) -> Unit,
    onJump: (StorySection) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val names = sections.map { it.name }.toSet()
    Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
        HorizontalDivider()
        Row(
            Modifier.navigationBarsPadding().padding(vertical = DesignTokens.Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionIndexBar(
                sections = sections.map { ChipOption(it.name, stringResource(it.title)) },
                currentKey = current?.name,
                onJump = { key -> sections.firstOrNull { it.name == key }?.let(onJump) },
                modifier = Modifier.weight(1f),
            )
            Box {
                IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.detail_section_options)) }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.detail_expand_all)) },
                        enabled = names.any { it in collapsed },
                        onClick = {
                            menuOpen = false
                            onCollapsedChange(emptySet())
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.detail_collapse_all)) },
                        enabled = !collapsed.containsAll(names),
                        onClick = {
                            menuOpen = false
                            onCollapsedChange(names)
                        },
                    )
                }
            }
        }
    }
}

/** Shown when the window is FLAG_SECURE: the shush sketch (the one mini on this screen) and the plain words. */
@Composable
private fun CaptureBlockedChip() {
    val text = stringResource(R.string.detail_capture_blocked)
    Row(
        Modifier.clip(DesignTokens.Shape.chip).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)).padding(horizontal = DesignTokens.Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
    ) {
        ShushCamera(compact = true, description = null)
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** CVE ids in monospace; techniques underlined (a non-colour cue that they name a reference, not plain tags). */
@Composable
private fun IndicatorChip(indicator: Indicator) {
    val base = MaterialTheme.typography.labelMedium
    val style =
        when (indicator.kind) {
            IndicatorKind.Plain -> base
            IndicatorKind.Cve -> base.copy(fontFamily = FontFamily.Monospace)
            IndicatorKind.Technique -> base.copy(textDecoration = TextDecoration.Underline)
        }
    val color = if (indicator.kind == IndicatorKind.Technique) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        indicator.text,
        style = style,
        color = color,
        maxLines = 1,
        modifier = Modifier.clip(DesignTokens.Shape.chip).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

@Composable
private fun DetailSkeleton() {
    val description = stringResource(R.string.detail_loading_description)
    Column(
        Modifier.padding(horizontal = DesignTokens.Spacing.screen).semantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m),
    ) {
        repeat(3) {
            SkeletonBlock(Modifier.fillMaxWidth().height(110.dp), DesignTokens.Shape.card)
        }
        Spacer(Modifier.height(DesignTokens.Spacing.s))
        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
            repeat(4) { SkeletonBlock(Modifier.height(28.dp).fillMaxWidth(0.2f)) }
        }
    }
}

/** Marks the scrolling body, which is not the only thing on screen that scrolls. */
internal const val STORY_LIST_TAG = "story_list"

private val HEADER_HEIGHT = 280.dp

/** Room above the title block for the back and help buttons. */
private val HEADER_TOP_CLEARANCE = 56.dp

/** The back and help buttons, which sit over the list. */
private val TOP_BAR_HEIGHT = 48.dp

/** Rounding room, so a section that was just jumped to counts as reached. */
private val LINE_SLACK = 2.dp

/** A section has finished unfolding once its height has held still for this many frames. */
private const val SETTLED_FRAMES = 6
private const val SUMMARY_INDICATORS = 3
