package io.github.darkpandawarrior.threatwatch.feature.story

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDecoration
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionLabel
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.ShushCamera
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.os.bundleOf
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.DEFAULT_ARGS_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ChipCascade
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.ErrorState
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpIconButton
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpItem
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionCard
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionChip
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SkeletonBlock
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StatusPill
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThreatColors
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.TlpBadge
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.SharedScopes
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.staggeredEnter
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.storySectionKey
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.storySharedBounds
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.storyTitleKey
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.userMessage
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.security.ExternalLinks
import io.github.darkpandawarrior.threatwatch.core.security.SecureWindow

@Composable
fun StoryDetailDestination(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    scopes: SharedScopes? = null,
    viewModel: StoryDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val secure by viewModel.secureWindow.collectAsStateWithLifecycle()
    SecureWindow(enabled = secure)
    val context = LocalContext.current
    val cannotOpen = stringResource(R.string.detail_open_source_failed)
    StoryDetailScreen(
        key = viewModel.key,
        hintTitle = viewModel.hintTitle,
        hintSection = viewModel.hintSection,
        state = state,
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
) {
    val owner = checkNotNull(LocalViewModelStoreOwner.current) { "no ViewModelStoreOwner" }
    val base = (owner as? HasDefaultViewModelProviderFactory)?.defaultViewModelCreationExtras ?: CreationExtras.Empty
    val extras = MutableCreationExtras(base).apply { this[DEFAULT_ARGS_KEY] = bundleOf(StoryRoute.Args.ACTIVITY_KEY to activityKey) }
    // The store is the host screen's (the models go when it does); the factory is the activity's, which is the Hilt-aware one
    // (a NavBackStackEntry's own default factory cannot build an @HiltViewModel).
    val activity = generateSequence(LocalContext.current) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<ComponentActivity>().first()
    val viewModel: StoryDetailViewModel =
        viewModel(owner, key = "story-pane-$activityKey", factory = activity.defaultViewModelProviderFactory, extras = extras)
    StoryDetailDestination(onBack = onBack, modifier = modifier, viewModel = viewModel)
}

@Composable
fun StoryDetailScreen(
    key: String,
    hintTitle: String?,
    hintSection: String?,
    state: StoryDetailState,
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
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = DesignTokens.Spacing.huge),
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
                is StoryDetailState.Loaded -> {
                    indicatorStrip(state.story)
                    storyBody(state.story, onOpenSource)
                }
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

private fun androidx.compose.foundation.lazy.LazyListScope.storyBody(
    story: Story,
    onOpenSource: (String) -> Unit,
) {
    var index = 0
    fun textCard(
        id: String,
        titleRes: Int,
        text: String?,
    ) {
        if (text.isNullOrBlank()) return
        val i = index++
        item(key = id) {
            SectionCard(
                title = stringResource(titleRes),
                modifier = Modifier.padding(horizontal = DesignTokens.Spacing.screen).staggeredEnter(i),
            ) { Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface) }
        }
    }
    textCard("glance", R.string.detail_at_a_glance, story.atAGlance)
    textCard("summary", R.string.detail_summary, story.summary)
    textCard("how", R.string.detail_how_it_works, story.howTheAttackWorks)
    textCard("observation", R.string.detail_analyst_observation, story.analystObservation)
    val chipGroups =
        listOf(
            R.string.detail_actors to story.actorNames,
            R.string.detail_malware to story.malware,
            R.string.detail_tools to story.tools,
            R.string.detail_techniques to story.techniques,
            R.string.detail_cves to story.cves,
            R.string.detail_vendors to story.vendors,
            R.string.detail_products to story.products,
            R.string.detail_sectors to story.targetSectors,
            R.string.detail_countries to story.targetCountries,
        )
    chipGroups.filter { it.second.isNotEmpty() }.forEach { (labelRes, tags) ->
        item(key = "chips-$labelRes") {
            ChipCascade(stringResource(labelRes), tags, Modifier.padding(horizontal = DesignTokens.Spacing.screen))
        }
    }
    item(key = "source") {
        Column(
            Modifier.padding(horizontal = DesignTokens.Spacing.screen).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
        ) {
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

/** One line of the things an analyst looks for first, right under the title: actors, malware, CVEs, techniques. */
private fun androidx.compose.foundation.lazy.LazyListScope.indicatorStrip(story: Story) {
    val chips =
        story.actorNames.map { Indicator(it, IndicatorKind.Plain) } +
            story.malware.map { Indicator(it, IndicatorKind.Plain) } +
            story.cves.map { Indicator(it, IndicatorKind.Cve) } +
            story.techniques.map { Indicator(it, IndicatorKind.Technique) }
    if (chips.isEmpty()) return
    item(key = "indicators") {
        val label = stringResource(R.string.detail_indicators)
        Column(Modifier.padding(horizontal = DesignTokens.Spacing.screen), verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
            SectionLabel(label)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
                chips.forEach { IndicatorChip(it) }
            }
        }
    }
}

private enum class IndicatorKind { Plain, Cve, Technique }

private data class Indicator(
    val text: String,
    val kind: IndicatorKind,
)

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

private val HEADER_HEIGHT = 280.dp

/** Room above the title block for the back and help buttons. */
private val HEADER_TOP_CLEARANCE = 56.dp
