package io.github.darkpandawarrior.threatwatch.feature.debug

import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val actions =
        remember(viewModel) {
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
) {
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
        snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = TOOLBAR_CLEARANCE)) },
    ) { inner ->
        Box(Modifier.padding(inner).fillMaxSize()) {
            // The toolbar goes first in the tree so it takes focus before the content (it is drawn above it).
            HorizontalFloatingToolbar(
                expanded = true,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 8.dp).zIndex(1f),
            ) {
                DebugSection.entries.forEachIndexed { index, s ->
                    if (index == sectionIndex) {
                        FilledTonalButton(onClick = {}, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(s.labelRes), maxLines = 1) }
                    } else {
                        TextButton(onClick = { sectionIndex = index }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(s.labelRes), maxLines = 1) }
                    }
                }
            }
            // Content scrolls under the toolbar, so every list leaves room for it at the bottom.
            val padding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = TOOLBAR_CLEARANCE)
            when (section) {
                DebugSection.Tools -> ToolsSection(state, actions, notificationPermissionRequested, padding, Modifier.fillMaxSize())
                DebugSection.Requests -> RequestLogSection(requestLog, onClearLog, padding, Modifier.fillMaxSize())
                DebugSection.Motion -> MotionSection(padding, Modifier.fillMaxSize(), now, zone)
                DebugSection.Sketches -> SketchGallery(Modifier.padding(bottom = TOOLBAR_CLEARANCE))
            }
        }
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

// The toolbar is 64dp tall and floats 8dp above the bottom edge; the rest is breathing room so the last card is never under it.
private val TOOLBAR_CLEARANCE = 120.dp
