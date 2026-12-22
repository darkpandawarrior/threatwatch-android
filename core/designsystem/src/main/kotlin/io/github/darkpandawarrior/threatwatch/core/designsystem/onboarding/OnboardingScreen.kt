package io.github.darkpandawarrior.threatwatch.core.designsystem.onboarding

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.R
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpIconButton
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpItem
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.PageIndicator
import io.github.darkpandawarrior.threatwatch.core.designsystem.permission.NotificationPermissionState
import io.github.darkpandawarrior.threatwatch.core.designsystem.permission.notificationSettingsIntent
import io.github.darkpandawarrior.threatwatch.core.designsystem.permission.rememberNotificationPermissionState
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.OnboardNotify
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.OnboardSubscribe
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.OnboardWatch
import kotlinx.coroutines.launch

/** Three pages, in order. */
const val ONBOARDING_PAGES = 3

/**
 * The first-run intro: a pager of three pencil scenes (watch, subscribe, notify). The illustration drifts at half
 * the pager's speed and the words at full speed, so the pages feel layered. The last page holds the real
 * notification step: asking is the main action until the user has answered, and "Not now" always finishes. Stateless: [notification] and the two callbacks come from
 * [OnboardingDestination] (or a test).
 */
@Composable
fun OnboardingScreen(
    notification: NotificationPermissionState,
    onAllowNotifications: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    initialPage: Int = 0,
) {
    val pager = rememberPagerState(initialPage = initialPage, pageCount = { ONBOARDING_PAGES })
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == ONBOARDING_PAGES - 1
    val asking = last && notification == NotificationPermissionState.CanAsk
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = DesignTokens.Spacing.xxl)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                HelpIconButton(
                    title = stringResource(R.string.onb_help_title),
                    items = listOf(HelpItem(stringResource(R.string.onb_help_heading), stringResource(R.string.onb_help_body))),
                )
                // Keeps its space on the last page so the layout does not jump.
                TextButton(onClick = onFinish, enabled = !last) { Text(if (last) "" else stringResource(R.string.onb_skip)) }
            }
            HorizontalPager(pager, Modifier.weight(1f)) { page ->
                // How far this page is from centre, in pages: 0 centred, 1 one page to the right.
                val offset = (page - pager.currentPage) - pager.currentPageOffsetFraction
                OnboardingPage(page, offset, notification, onAllowNotifications, onOpenNotificationSettings)
            }
            Column(Modifier.fillMaxWidth().padding(vertical = DesignTokens.Spacing.l), horizontalAlignment = Alignment.CenterHorizontally) {
                PageIndicator(pager.currentPage, ONBOARDING_PAGES)
                Spacer(Modifier.height(DesignTokens.Spacing.l))
                Button(
                    onClick = {
                        when {
                            asking -> onAllowNotifications()
                            last -> onFinish()
                            else -> scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) {
                    val label =
                        when {
                            asking -> R.string.onb_notify_allow
                            last -> R.string.onb_done
                            else -> R.string.onb_next
                        }
                    Text(stringResource(label), textAlign = TextAlign.Center)
                }
                // Keeps its space on every page so the button above does not move.
                Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                    if (asking) TextButton(onClick = onFinish) { Text(stringResource(R.string.onb_not_now)) }
                }
            }
        }
    }
}

@Composable
private fun OnboardingPage(
    page: Int,
    offset: Float,
    notification: NotificationPermissionState,
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val title = stringResource(listOf(R.string.onb_watch_title, R.string.onb_subscribe_title, R.string.onb_notify_title)[page])
    val body = stringResource(listOf(R.string.onb_watch_body, R.string.onb_subscribe_body, R.string.onb_notify_body)[page])
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // The pager already moves the page 1x; pulling the picture back by half of that makes it travel at 0.5x.
        Column(Modifier.graphicsLayer { translationX = -offset * size.width * PARALLAX }) {
            when (page) {
                0 -> OnboardWatch(Modifier.widthIn(max = 360.dp))
                1 -> OnboardSubscribe(Modifier.widthIn(max = 360.dp))
                else -> OnboardNotify(Modifier.widthIn(max = 360.dp))
            }
        }
        Spacer(Modifier.height(DesignTokens.Spacing.xxl))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(DesignTokens.Spacing.m))
        Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (page == ONBOARDING_PAGES - 1) {
            Spacer(Modifier.height(DesignTokens.Spacing.xxl))
            NotificationStep(notification, onAllow, onOpenSettings)
        }
    }
}

private const val PARALLAX = 0.5f

/** The real permission step: ask, or say it is on, or point at settings. Always optional. */
@Composable
private fun NotificationStep(
    state: NotificationPermissionState,
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    when (state) {
        NotificationPermissionState.Granted ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.onb_notify_on), style = MaterialTheme.typography.bodyMedium)
            }
        // Not yet answered: the button at the foot of the screen asks.
        NotificationPermissionState.CanAsk -> Unit
        NotificationPermissionState.ShowRationale ->
            OutlinedButton(onClick = onAllow) { Text(stringResource(R.string.onb_notify_allow)) }
        NotificationPermissionState.PermanentlyDenied ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
                Text(
                    stringResource(R.string.onb_notify_denied),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                OutlinedButton(onClick = onOpenSettings) { Text(stringResource(R.string.ds_notif_open_settings)) }
            }
    }
}

/**
 * [OnboardingScreen] wired to the platform: reads the live permission state (refreshed on every resume, so a trip
 * to settings is noticed), shows the system dialog, and opens the right settings page.
 */
@Composable
fun OnboardingDestination(
    wasRequested: Boolean,
    onRequested: () -> Unit,
    channelId: String,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val state = rememberNotificationPermissionState(wasRequested, channelId, refresh)
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            onRequested()
            refresh++
        }
    OnboardingScreen(
        notification = state,
        onAllowNotifications = { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) },
        onOpenNotificationSettings = { context.startActivity(notificationSettingsIntent(context, channelId)) },
        onFinish = onFinish,
        modifier = modifier,
    )
}
