package io.github.darkpandawarrior.threatwatch.feature.story

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.hilt.navigation.compose.hiltViewModel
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
        onOpenSource = { url -> if (!context.openUrl(url)) Toast.makeText(context, cannotOpen, Toast.LENGTH_SHORT).show() },
        modifier = modifier,
        scopes = scopes,
    )
}

/** ACTION_VIEW rather than Custom Tabs: no extra dependency, and the reader's own browser is what they expect. */
private fun Context.openUrl(url: String): Boolean =
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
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
            item(key = "header") { DetailHeader(key, title, section, loaded, listState, scopes) }
            when (state) {
                StoryDetailState.Loading -> item(key = "loading") { DetailSkeleton() }
                is StoryDetailState.Failed ->
                    item(key = "error") {
                        ErrorState(
                            message = state.error.userMessage(),
                            modifier = Modifier.height(260.dp),
                            onRetry = if (state.error == io.github.darkpandawarrior.threatwatch.core.model.DataError.NotFound) null else onRetry,
                        )
                    }
                is StoryDetailState.Loaded -> storyBody(state.story, onOpenSource)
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
) {
    Box(Modifier.fillMaxWidth().height(HEADER_HEIGHT)) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset * 0.5f else 0f
                }.background(
                    Brush.verticalGradient(
                        listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.background),
                    ),
                ),
        )
        Column(
            Modifier.align(Alignment.BottomStart).padding(horizontal = DesignTokens.Spacing.screen).padding(bottom = DesignTokens.Spacing.l),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s), verticalAlignment = Alignment.CenterVertically) {
                if (section.isNotEmpty()) SectionChip(section, Modifier.storySharedBounds(storySectionKey(key), scopes))
                if (story != null) TlpBadge(story.tlp, glow = true)
                if (story?.isRansomware == true) {
                    StatusPill(stringResource(io.github.darkpandawarrior.threatwatch.core.designsystem.R.string.ds_ransomware), ThreatColors.ransomware)
                }
            }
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
                    stringResource(R.string.detail_source) + ": " + story.source,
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
