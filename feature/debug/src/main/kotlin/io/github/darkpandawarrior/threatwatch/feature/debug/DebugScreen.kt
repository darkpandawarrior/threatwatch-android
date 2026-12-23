package io.github.darkpandawarrior.threatwatch.feature.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpIconButton
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpItem
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.SketchGallery
import io.github.darkpandawarrior.threatwatch.feature.debug.lab.LabSection
import io.github.darkpandawarrior.threatwatch.feature.debug.lab.LabViewModel
import io.github.darkpandawarrior.threatwatch.feature.debug.lab.buildLine
import io.github.darkpandawarrior.threatwatch.feature.debug.lab.labReport
import java.time.Instant
import java.time.ZoneId

private enum class DebugSection(val labelRes: Int) {
    /** Only against the server inside the app: a build on another backend does not list it. */
    Lab(R.string.debug_section_lab),
    Tools(R.string.debug_section_tools),
    Requests(R.string.debug_section_requests),
    Motion(R.string.debug_section_motion),
    Sketches(R.string.debug_section_sketches),
}

/**
 * The debug console. Sections are switched by a toolbar below the page: [DebugSection.Lab] (the attack lab, first,
 * on the fake server only), [DebugSection.Tools] (fake-backend faults,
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
    labViewModel: LabViewModel = hiltViewModel(),
) {
    val lab by labViewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val copier = rememberCopier()
    val reportLabel = stringResource(R.string.lab_report_label)
    val open = stringArrayResource(R.array.lab_open_threats).zip(stringArrayResource(R.array.lab_open_stops))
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
        lab =
            if (state.isFake) {
                { padding ->
                    LabSection(
                        state = lab,
                        onRun = labViewModel::run,
                        onRunAll = labViewModel::runAll,
                        onStop = labViewModel::stop,
                        onCopyReport = { copier.copy(reportLabel, labReport(lab, buildLine(context), open), sensitive = false) },
                        contentPadding = padding,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else {
                null
            },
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
    // The attack lab's page, or null where there is none to list.
    lab: (@Composable (PaddingValues) -> Unit)? = null,
) {
    val pages = DebugSection.entries.filter { it != DebugSection.Lab || lab != null }
    var chosen by rememberSaveable { mutableStateOf<DebugSection?>(null) }
    val section = chosen?.takeIf { it in pages } ?: pages.first()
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
        snackbarHost = { SnackbarHost(snackbar) },
        // Below the page, not floating over it, so no control is ever behind it. The shell has already kept clear of
        // the navigation bar.
        bottomBar = {
            // Still read out before the page it switches.
            Box(Modifier.fillMaxWidth().padding(8.dp).semantics { isTraversalGroup = true; traversalIndex = -1f }, contentAlignment = Alignment.Center) {
                PageSwitcher(pages = pages, selected = section, onSelect = { chosen = it })
            }
        },
    ) { inner ->
        Box(Modifier.padding(inner).fillMaxSize()) {
            val padding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)
            when (section) {
                DebugSection.Lab -> lab?.invoke(padding)
                DebugSection.Tools -> ToolsSection(state, actions, notificationPermissionRequested, padding, Modifier.fillMaxSize(), stress)
                DebugSection.Requests -> RequestLogSection(requestLog, onClearLog, padding, Modifier.fillMaxSize())
                DebugSection.Motion -> MotionSection(padding, Modifier.fillMaxSize(), now, zone)
                DebugSection.Sketches -> SketchGallery()
            }
        }
    }
}

/**
 * The floating toolbar, or at large text a panel that wraps: the toolbar is one row and cut the last page's name off.
 * Five names on a phone held upright take the same panel with tighter buttons, which fit on one row.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PageSwitcher(
    pages: List<DebugSection>,
    selected: DebugSection,
    onSelect: (DebugSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val narrow = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } < ROW_WIDTH && pages.size > ROW_PAGES
    val tight = PaddingValues(horizontal = 8.dp, vertical = 8.dp).takeIf { narrow }
    val buttons: @Composable () -> Unit = {
        pages.forEach { page ->
            val name = stringResource(page.labelRes)
            if (page == selected) {
                FilledTonalButton(onClick = {}, modifier = Modifier.heightIn(min = 48.dp), contentPadding = tight ?: ButtonDefaults.ContentPadding) { Text(name, maxLines = 1) }
            } else {
                TextButton(onClick = { onSelect(page) }, modifier = Modifier.heightIn(min = 48.dp), contentPadding = tight ?: ButtonDefaults.TextButtonContentPadding) { Text(name, maxLines = 1) }
            }
        }
    }
    if (LocalDensity.current.fontScale > LARGE_TEXT || narrow) {
        Surface(modifier, shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            FlowRow(Modifier.padding(8.dp), horizontalArrangement = Arrangement.Center) { buttons() }
        }
    } else {
        HorizontalFloatingToolbar(expanded = true, modifier = modifier) { buttons() }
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

// Past this text size the names do not fit on one row of a phone.
private const val LARGE_TEXT = 1.3f

// Five names need more than a phone held upright has.
private const val ROW_PAGES = 4
private val ROW_WIDTH = 480.dp
