package io.github.darkpandawarrior.threatwatch.feature.story

import android.content.ContextWrapper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ChipOption
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.CollapsibleSection
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ErrorState
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpIconButton
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpItem
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.PivotChip
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionCard
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionChip
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionIndexBar
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionLabel
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SkeletonBlock
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StatusPill
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.TlpBadge
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.TickingText
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.TimeLeft
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.SharedScopes
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.staggeredEnter
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.storySectionKey
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.storySharedBounds
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.storyTitleKey
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.ShushCamera
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.userMessage
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThreatColors
import io.github.darkpandawarrior.threatwatch.core.domain.RelativeTime
import io.github.darkpandawarrior.threatwatch.core.domain.insight.FieldMatch
import io.github.darkpandawarrior.threatwatch.core.domain.insight.MatchResult
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Watch
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.security.ExternalLinks
import io.github.darkpandawarrior.threatwatch.core.security.SecureWindow
import io.github.darkpandawarrior.threatwatch.core.security.TlpSharing
import io.github.darkpandawarrior.threatwatch.core.security.tlpSharing
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun StoryDetailDestination(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    scopes: SharedScopes? = null,
    onOpenFiltered: (FeedFilters) -> Unit = {},
    onOpenSubscription: (String) -> Unit = {},
    onWatch: ((Watch) -> Unit)? = null,
    viewModel: StoryDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val secure by viewModel.secureWindow.collectAsStateWithLifecycle()
    val collapsed by viewModel.collapsed.collectAsStateWithLifecycle()
    val why by viewModel.why.collectAsStateWithLifecycle()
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
        why = why,
        onOpenFiltered = onOpenFiltered,
        onOpenSubscription = onOpenSubscription,
        onWatch = onWatch,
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
    onWatch: ((Watch) -> Unit)? = null,
) {
    val owner = checkNotNull(LocalViewModelStoreOwner.current) { "no ViewModelStoreOwner" }
    val base = (owner as? HasDefaultViewModelProviderFactory)?.defaultViewModelCreationExtras ?: CreationExtras.Empty
    val extras = MutableCreationExtras(base).apply { this[DEFAULT_ARGS_KEY] = bundleOf(StoryRoute.Args.ACTIVITY_KEY to activityKey) }
    // The store is the host screen's (the models go when it does); the factory is the activity's, which is the Hilt-aware one
    // (a NavBackStackEntry's own default factory cannot build an @HiltViewModel).
    val activity = generateSequence(LocalContext.current) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<ComponentActivity>().first()
    val viewModel: StoryDetailViewModel =
        viewModel(owner, key = "story-pane-$activityKey", factory = activity.defaultViewModelProviderFactory, extras = extras)
    StoryDetailDestination(onBack = onBack, modifier = modifier, onOpenFiltered = onOpenFiltered, onWatch = onWatch, viewModel = viewModel)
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
    why: WhyMatched? = null,
    onOpenFiltered: (FeedFilters) -> Unit = {},
    onOpenSubscription: (String) -> Unit = {},
    zone: ZoneId = ZoneId.systemDefault(),
    clockNow: () -> Instant = Instant::now,
    onWatch: ((Watch) -> Unit)? = null,
) {
    val listState = rememberLazyListState()
    val loaded = (state as? StoryDetailState.Loaded)?.story
    val title = loaded?.title ?: hintTitle.orEmpty()
    val section = loaded?.sectionLabel ?: hintSection.orEmpty()
    val sections = remember(loaded) { loaded?.sections().orEmpty() }
    // Here and not in the list, so reading aloud goes on when the lead is scrolled away.
    val narrator = rememberStoryNarrator(key)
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
            ) ?: sections.firstOrNull() // Above the first section, when the takeaway fills the screen.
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
                item(key = "header") { DetailHeader(key, title, section, loaded, scopes, screenProtected && loaded != null) }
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
                    is StoryDetailState.Loaded -> {
                        item(key = "lead") { StoryLead(state.story, narrator, zone, clockNow, why, onOpenSubscription, onWatch, onOpenFiltered) }
                        storySections(state.story, sections, collapsed, onCollapsedChange, onOpenFiltered, onOpenSource)
                    }
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding()
                    .padding(horizontal = DesignTokens.Spacing.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.detail_back)) }
                if (loaded != null) TlpBadge(loaded.tlp, glow = false)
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
                    jump = Jump(index = sections.indexOf(target) + ITEMS_BEFORE_SECTIONS, unfolding = folded)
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

/** Section, chips and headline, below the top bar. */
@Composable
private fun DetailHeader(
    key: String,
    title: String,
    section: String,
    story: Story?,
    scopes: SharedScopes?,
    captureBlocked: Boolean,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = DesignTokens.Spacing.screen)
            .padding(top = HEADER_TOP_CLEARANCE, bottom = DesignTokens.Spacing.s),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
    ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (section.isNotEmpty()) SectionChip(section, Modifier.storySharedBounds(storySectionKey(key), scopes))
                // A section that already says ransomware makes the pill a repeat.
                if (story?.isRansomware == true && !section.contains("ransomware", ignoreCase = true)) {
                    StatusPill(stringResource(io.github.darkpandawarrior.threatwatch.core.designsystem.R.string.ds_ransomware), ThreatColors.ransomware)
                }
            }
            // The guard with the shield is the one moving scene where sharing is off.
            if (captureBlocked) CaptureBlockedChip(scene = tlpSharing(story?.tlp) != TlpSharing.Blocked)
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.storySharedBounds(storyTitleKey(key), scopes).sensitiveStoryText(story?.tlp).semantics { heading() },
            )
    }
}

/**
 * What is read first: when and where the story was published, why it is in the subscription it was opened from,
 * and the takeaway, as the opening paragraph. Watch, Share and Listen follow, so they do not push the takeaway down,
 * and then the names, each kind in its own row.
 */
@Composable
private fun StoryLead(
    story: Story,
    narrator: StoryNarrator,
    zone: ZoneId,
    clockNow: () -> Instant,
    why: WhyMatched?,
    onOpenSubscription: (String) -> Unit,
    onWatch: ((Watch) -> Unit)?,
    onOpenFiltered: (FeedFilters) -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = DesignTokens.Spacing.screen),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m),
    ) {
        MetaLine(story, zone)
        AgeLine(story.publishedAt, zone, clockNow)
        if (why != null) WhyLine(why, story.tlp, onOpenSubscription)
        if (story.atAGlance.isNotBlank()) {
            Text(
                story.atAGlance,
                Modifier.sensitiveStoryText(story.tlp),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        StoryActionsBar(story, narrator, onWatch = onWatch)
        val rows = story.nameRows()
        if (rows.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
                rows.forEach { (label, names) -> NameRow(label, names, story.tlp, onOpenFiltered) }
            }
        }
    }
}

/**
 * How long ago a story of the last week was published, counting while it is read. TalkBack is told once, without
 * the seconds. An older story has its date and nothing more.
 */
@Composable
private fun AgeLine(
    publishedAt: Instant,
    zone: ZoneId,
    clockNow: () -> Instant,
) {
    val now = clockNow()
    val age = Duration.between(publishedAt, now)
    if (age.isNegative || age >= TICKING_AGE) return
    val locale = LocalConfiguration.current.locales[0]
    val days = stringResource(R.string.detail_age_days)
    val hours = stringResource(R.string.detail_age_hours)
    val minutes = stringResource(R.string.detail_age_minutes)
    TickingText(
        sample = String.format(locale, days, 6, 23, 59, 59),
        style = MaterialTheme.typography.titleMedium,
        description = stringResource(R.string.detail_age_description, RelativeTime.ago(now, publishedAt, zone)),
        modifier = Modifier.testTag(AGE_TAG),
        color = MaterialTheme.colorScheme.onSurface,
    ) {
        val gone = TimeLeft.until(publishedAt, clockNow())
        when {
            gone.days > 0 -> String.format(locale, days, gone.days, gone.hours, gone.minutes, gone.seconds)
            gone.hours > 0 -> String.format(locale, hours, gone.hours, gone.minutes, gone.seconds)
            else -> String.format(locale, minutes, gone.minutes, gone.seconds)
        }
    }
}

/** Published, read time and source; any that the story lacks is left out. */
@Composable
private fun MetaLine(
    story: Story,
    zone: ZoneId,
) {
    val locale = LocalConfiguration.current.locales[0]
    val published =
        remember(story.publishedAt, zone, locale) {
            // The mapper turns a time it cannot read into 1970.
            story.publishedAt.takeIf { it != Instant.EPOCH }?.let {
                DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale).withZone(zone).format(it)
            }
        }
    val readTime =
        if (story.readTimeMinutes > 0) {
            stringResource(io.github.darkpandawarrior.threatwatch.core.designsystem.R.string.ds_story_read_time, story.readTimeMinutes)
        } else {
            null
        }
    val parts = listOfNotNull(published, readTime, story.source.takeIf { it.isNotBlank() }?.let { sourceName(it) })
    if (parts.isEmpty()) return
    Text(
        parts.joinToString(stringResource(R.string.detail_meta_separator)),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun WhyLine(
    why: WhyMatched,
    tlp: Tlp,
    onOpenSubscription: (String) -> Unit,
) {
    val style = MaterialTheme.typography.bodyMedium
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Column {
        when (why) {
            WhyMatched.Unavailable -> Text(stringResource(R.string.detail_why_gone), style = style, color = color)
            is WhyMatched.Checked -> {
                // The sentence quotes values of the report.
                Text(why.sentence(), Modifier.sensitiveStoryText(tlp), style = style, color = color)
                if (why.paused) Text(stringResource(R.string.detail_why_paused), style = style, color = color)
                TextButton(
                    onClick = { onOpenSubscription(why.subscriptionId) },
                    contentPadding = PaddingValues(vertical = DesignTokens.Spacing.s),
                ) { Text(stringResource(R.string.detail_why_open)) }
            }
        }
    }
}

@Composable
private fun WhyMatched.Checked.sentence(): String {
    val separator = stringResource(R.string.detail_list_separator)

    @Composable
    fun fields(on: List<FieldMatch>) = on.map { stringResource(it.field.whyLabel, it.values.joinToString(separator)) }.joinToString(separator)

    return when (val result = result) {
        is MatchResult.Fits -> stringResource(R.string.detail_why_fits, name, fields(result.on))
        is MatchResult.Unknown ->
            if (result.on.isEmpty()) {
                stringResource(R.string.detail_why_unchecked, name)
            } else {
                stringResource(R.string.detail_why_partly, name, fields(result.on))
            }
        MatchResult.DoesNotFit -> stringResource(R.string.detail_why_not, name)
    }
}

private val FilterField.whyLabel: Int
    @StringRes get() =
        when (this) {
            FilterField.Categories -> R.string.detail_why_category
            FilterField.Actors -> R.string.detail_why_actor
            FilterField.RansomwareFamilies -> R.string.detail_why_malware
            FilterField.Products -> R.string.detail_why_product
            FilterField.Vendors -> R.string.detail_why_vendor
            FilterField.Tools -> R.string.detail_why_tool
            FilterField.Techniques -> R.string.detail_why_technique
            FilterField.TargetSectors -> R.string.detail_why_sector
            FilterField.TargetCountries -> R.string.detail_why_country
        }

private fun LazyListScope.storySections(
    story: Story,
    sections: List<StorySection>,
    collapsed: Set<String>,
    onCollapsedChange: (Set<String>) -> Unit,
    onOpenFiltered: (FeedFilters) -> Unit,
    onOpenSource: (String) -> Unit,
) {
    sections.forEachIndexed { index, section ->
        item(key = section.name) {
            val groups = if (section == StorySection.Entities) story.entityGroups() else emptyList()
            val separator = stringResource(R.string.detail_list_separator)
            val summary =
                when (section) {
                    StorySection.Entities -> groups.map { stringResource(it.first) }.joinToString(separator)
                    StorySection.Source -> story.source.takeIf { it.isNotBlank() }?.let { sourceName(it) }
                    StorySection.Summary, StorySection.HowItWorks, StorySection.AnalystObservation -> null
                }
            SectionCard(
                modifier = Modifier.padding(horizontal = DesignTokens.Spacing.screen).staggeredEnter(index),
                contentPadding = 0.dp,
            ) {
                CollapsibleSection(
                    title = stringResource(section.title),
                    expanded = section.name !in collapsed,
                    onExpandedChange = { open -> onCollapsedChange(if (open) collapsed - section.name else collapsed + section.name) },
                    count = if (section == StorySection.Entities) groups.sumOf { it.second.size } else null,
                    summary = summary,
                    // The folded header repeats names from the report.
                    summaryModifier = Modifier.sensitiveStoryText(story.tlp),
                ) {
                    val inset =
                        Modifier.padding(
                            start = DesignTokens.Spacing.screen,
                            end = DesignTokens.Spacing.screen,
                            bottom = DesignTokens.Spacing.l,
                        )
                    when (section) {
                        StorySection.Entities ->
                            Column(inset, verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m)) {
                                groups.forEach { (label, names) -> NameGroup(label, names, story.tlp, onOpenFiltered) }
                            }
                        StorySection.Source -> SourceLinks(story, onOpenSource, inset)
                        StorySection.Summary, StorySection.HowItWorks, StorySection.AnalystObservation ->
                            Text(
                                story.prose(section).orEmpty(),
                                inset.sensitiveStoryText(story.tlp),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                    }
                }
            }
        }
    }
}

/** The API sends a key for the feed it read; one not known here is shown with spaces for its underscores. */
@Composable
private fun sourceName(raw: String): String =
    when (raw) {
        "rss_feed" -> stringResource(R.string.detail_source_rss)
        "vendor_advisory" -> stringResource(R.string.detail_source_vendor)
        "gov_cert" -> stringResource(R.string.detail_source_cert)
        "research_blog" -> stringResource(R.string.detail_source_research)
        "news_wire" -> stringResource(R.string.detail_source_news)
        else -> raw.replace('_', ' ')
    }

/** A kind of name and the names of that kind beside it; above them once large text leaves no room beside. */
@Composable
private fun NameRow(
    @StringRes label: Int,
    names: List<Indicator>,
    tlp: Tlp,
    onOpenFiltered: (FeedFilters) -> Unit,
) {
    val scale = LocalDensity.current.fontScale
    val text: @Composable (Modifier) -> Unit = { place ->
        Text(stringResource(label), place, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (scale >= STACKED_NAMES_SCALE) {
        Column {
            text(Modifier)
            NameChips(names, tlp, onOpenFiltered)
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
            // As high as a chip, so the label sits level with the first one.
            text(Modifier.width(NAME_LABEL_WIDTH * scale).heightIn(min = 48.dp).wrapContentHeight())
            Box(Modifier.weight(1f)) { NameChips(names, tlp, onOpenFiltered) }
        }
    }
}

@Composable
private fun NameGroup(
    @StringRes label: Int,
    names: List<Indicator>,
    tlp: Tlp,
    onOpenFiltered: (FeedFilters) -> Unit,
) {
    Column {
        SectionLabel(stringResource(label))
        NameChips(names, tlp, onOpenFiltered)
    }
}

/** Every name looks the same and opens the stories about it. */
@Composable
private fun NameChips(
    names: List<Indicator>,
    tlp: Tlp,
    onOpenFiltered: (FeedFilters) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
        names.forEach { name ->
            PivotChip(
                name.text,
                onClick = { onOpenFiltered(name.filters()) },
                labelModifier = Modifier.sensitiveStoryText(tlp),
                monospace = name.isIdentifier,
            )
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
                stringResource(R.string.detail_source_named, sourceName(story.source)),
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
private fun CaptureBlockedChip(scene: Boolean) {
    val text = stringResource(R.string.detail_capture_blocked)
    Row(
        Modifier.clip(DesignTokens.Shape.chip).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)).padding(horizontal = DesignTokens.Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
    ) {
        if (scene) ShushCamera(compact = true, description = null)
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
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

/** Room above the title block for the top bar. */
private val HEADER_TOP_CLEARANCE = 56.dp

/** The top bar, which sits over the list. */
private val TOP_BAR_HEIGHT = 48.dp

private val TICKING_AGE: Duration = Duration.ofDays(7)
private const val AGE_TAG = "story-age"

/** Rounding room, so a section that was just jumped to counts as reached. */
private val LINE_SLACK = 2.dp

/** A section has finished unfolding once its height has held still for this many frames. */
private const val SETTLED_FRAMES = 6

/** The header and the lead come first in the list. */
private val NAME_LABEL_WIDTH = 80.dp
private const val STACKED_NAMES_SCALE = 1.5f
private const val ITEMS_BEFORE_SECTIONS = 2
