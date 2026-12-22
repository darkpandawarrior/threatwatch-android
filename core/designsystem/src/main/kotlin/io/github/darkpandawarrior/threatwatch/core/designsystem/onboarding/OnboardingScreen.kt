package io.github.darkpandawarrior.threatwatch.core.designsystem.onboarding

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import io.github.darkpandawarrior.threatwatch.core.designsystem.permission.NotificationPermissionState
import io.github.darkpandawarrior.threatwatch.core.designsystem.permission.notificationSettingsIntent
import io.github.darkpandawarrior.threatwatch.core.designsystem.permission.rememberNotificationPermissionState
import io.github.darkpandawarrior.threatwatch.core.designsystem.permission.wasAnswered
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.OnboardNotify

/** Below this height the drawing would leave the words no room. */
private val SCENE_MIN_HEIGHT = 320.dp

/**
 * The first-run intro, one page: what the app does, and the real notification step. Asking is the main action until the
 * user has answered, and "Not now" always finishes. The words scroll, and the drawing steps aside in a short window.
 * Stateless: [notification] and the two callbacks come from [OnboardingDestination] (or a test).
 */
@Composable
fun OnboardingScreen(
    notification: NotificationPermissionState,
    onAllowNotifications: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val asking = notification == NotificationPermissionState.CanAsk
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = DesignTokens.Spacing.xxl)) {
            BoxWithConstraints(Modifier.weight(1f)) {
                val room = maxHeight
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = room),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    if (room >= SCENE_MIN_HEIGHT) {
                        OnboardNotify(Modifier.widthIn(max = 360.dp))
                        Spacer(Modifier.height(DesignTokens.Spacing.xxl))
                    }
                    Text(
                        stringResource(R.string.onb_notify_title),
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(Modifier.height(DesignTokens.Spacing.m))
                    Text(
                        stringResource(R.string.onb_notify_body),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    if (!asking) {
                        Spacer(Modifier.height(DesignTokens.Spacing.xxl))
                        NotificationStep(notification, onAllowNotifications, onOpenNotificationSettings)
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(vertical = DesignTokens.Spacing.l), horizontalAlignment = Alignment.CenterHorizontally) {
                Button(
                    onClick = if (asking) onAllowNotifications else onFinish,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) {
                    Text(stringResource(if (asking) R.string.onb_notify_allow else R.string.onb_done), textAlign = TextAlign.Center)
                }
                // Keeps its space once answered so the button above does not move.
                Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                    if (asking) TextButton(onClick = onFinish) { Text(stringResource(R.string.onb_not_now)) }
                }
            }
        }
    }
}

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
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (wasAnswered(context, granted)) onRequested()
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
