package io.github.darkpandawarrior.threatwatch.feature.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpIconButton
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpItem
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.SketchGallery
import java.time.Instant
import java.time.ZoneId

private enum class DebugSection(val labelRes: Int) {
    Tools(R.string.debug_section_tools),
    Requests(R.string.debug_section_requests),
    Motion(R.string.debug_section_motion),
    Sketches(R.string.debug_section_sketches),
}

/**
 * The debug console. Sections are switched by a floating toolbar: [DebugSection.Tools] (fake-backend faults,
 * session, push, security, crash reporting), [DebugSection.Requests] (the request log), [DebugSection.Motion]
 * (every design-system primitive live) and [DebugSection.Sketches] (the sketch scene gallery).
 *
 * [notificationPermissionRequested] comes from the shell, which owns that one persisted bit.
 */
@Composable
fun DebugDestination(
    notificationPermissionRequested: Boolean,
    modifier: Modifier = Modifier,
    viewModel: DebugViewModel = hiltViewModel(),
    stressViewModel: StressViewModel = hiltViewModel(),
) {
    val stress by stressViewModel.state.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val actions =
        remember(viewModel, stressViewModel) {
            DebugActions(
                setLatency = viewModel::setLatency,
                setFailureMode = viewModel::setFailureMode,
                setFailureScope = viewModel::setFailureScope,
                expireToken = viewModel::expireTokenNow,
                publishStory = viewModel::publishStory,
                signIn = viewModel::signIn,
                signOut = viewModel::signOut,
                fireSeededPush = viewModel::fireSeededPush,
                recordNonFatal = viewModel::recordTestNonFatal,
                forceCrash = { viewModel.crashNow() },
                setScreenProtection = viewModel::setScreenProtection,
                applyPreset = viewModel::applyPreset,
                fireExpiredWindowPush = viewModel::fireExpiredWindowPush,
                sendPush = viewModel::sendPush,
                lastStatus = { viewModel.requestLog.lastStatus.value },
                setDataSize = viewModel::setDataSize,
                runStress = stressViewModel::run,
            )
        }
    DebugScreen(
        state = state,
        actions = actions,
        notice = notice,
        onNoticeShown = viewModel::noticeShown,
        requestLog = viewModel.requestLog,
        onClearLog = viewModel::clearRequestLog,
        notificationPermissionRequested = notificationPermissionRequested,
        modifier = modifier,
        stress = stress,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DebugScreen(
    state: DebugUiState,
    actions: DebugActions,
    notice: DebugNotice?,
    onNoticeShown: () -> Unit,
    requestLog: io.github.darkpandawarrior.threatwatch.core.network.RequestLog,
    onClearLog: () -> Unit,
    notificationPermissionRequested: Boolean,
    modifier: Modifier = Modifier,
    // What the Motion page's dial and countdown call now; a screenshot holds it still.
    now: () -> Instant = Instant::now,
    zone: ZoneId = ZoneId.systemDefault(),
    stress: StressState = StressState.Idle,
) {
    // Two rows of pages are taller than the toolbar, so what scrolls under them asks how tall they are.
    val density = LocalDensity.current
    var switcherHeight by remember { mutableStateOf(64.dp) }
    val clearance = switcherHeight + SWITCHER_GAP
    var sectionIndex by rememberSaveable { mutableIntStateOf(0) }
    val section = DebugSection.entries[sectionIndex]
    val snackbar = remember { SnackbarHostState() }
    val message = notice?.let { stringResource(it.messageRes()) }
    LaunchedEffect(notice) {
        if (message != null) {
            snackbar.showSnackbar(message)
            onNoticeShown()
        }
    }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.debug_title), modifier = Modifier.semantics { heading() }) },
                actions = {
                    HelpIconButton(
                        title = stringResource(R.string.debug_help_title),
                        items =
                            listOf(
                                HelpItem(stringResource(R.string.debug_help_tools_heading), stringResource(R.string.debug_help_tools_body)),
                                HelpItem(stringResource(R.string.debug_help_requests_heading), stringResource(R.string.debug_help_requests_body)),
                                HelpItem(stringResource(R.string.debug_help_motion_heading), stringResource(R.string.debug_help_motion_body)),
                            ),
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = clearance)) },
    ) { inner ->
        Box(Modifier.padding(inner).fillMaxSize()) {
            // The switcher goes first in the tree so it takes focus before the content (it is drawn above it).
            PageSwitcher(
                selected = section,
                onSelect = { sectionIndex = it.ordinal },
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                        .zIndex(1f)
                        .onSizeChanged { switcherHeight = with(density) { it.height.toDp() } },
            )
            // Content scrolls under the toolbar, so every list leaves room for it at the bottom.
            val padding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = clearance)
            when (section) {
                DebugSection.Tools -> ToolsSection(state, actions, notificationPermissionRequested, padding, Modifier.fillMaxSize(), stress)
                DebugSection.Requests -> RequestLogSection(requestLog, onClearLog, padding, Modifier.fillMaxSize())
                DebugSection.Motion -> MotionSection(padding, Modifier.fillMaxSize(), now, zone)
                DebugSection.Sketches -> SketchGallery(Modifier.padding(bottom = clearance))
            }
        }
    }
}

/**
 * The floating toolbar, or at large text a panel that wraps: the toolbar is one row and cut the last page's name off.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PageSwitcher(
    selected: DebugSection,
    onSelect: (DebugSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pages: @Composable () -> Unit = {
        DebugSection.entries.forEach { page ->
            val name = stringResource(page.labelRes)
            if (page == selected) {
                FilledTonalButton(onClick = {}, modifier = Modifier.heightIn(min = 48.dp)) { Text(name, maxLines = 1) }
            } else {
                TextButton(onClick = { onSelect(page) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(name, maxLines = 1) }
            }
        }
    }
    if (LocalDensity.current.fontScale > LARGE_TEXT) {
        Surface(modifier, shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            FlowRow(Modifier.padding(8.dp), horizontalArrangement = Arrangement.Center) { pages() }
        }
    } else {
        HorizontalFloatingToolbar(expanded = true, modifier = modifier) { pages() }
    }
}

private fun DebugNotice.messageRes(): Int =
    when (this) {
        DebugNotice.PushPosted -> R.string.debug_seeded_posted
        DebugNotice.PushNotShown -> R.string.debug_seeded_not_shown
        DebugNotice.NonFatalRecorded -> R.string.debug_non_fatal_recorded
        DebugNotice.SignedIn -> R.string.debug_signed_in_notice
        DebugNotice.SignedOut -> R.string.debug_signed_out_notice
        DebugNotice.StoryPublished -> R.string.debug_story_published
    }

// Past this text size the four names do not fit on one row of a phone.
private const val LARGE_TEXT = 1.3f

// The 8dp the switcher floats above the edge and room to breathe, so the last card is never under it.
private val SWITCHER_GAP = 56.dp
