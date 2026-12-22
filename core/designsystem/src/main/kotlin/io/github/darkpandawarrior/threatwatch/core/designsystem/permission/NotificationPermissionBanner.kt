package io.github.darkpandawarrior.threatwatch.core.designsystem.permission

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.R
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion

/** What the platform says right now, read fresh (it changes outside the app, in system settings). */
@Composable
fun rememberNotificationPermissionState(
    wasRequested: Boolean,
    channelId: String,
    refresh: Int,
): NotificationPermissionState {
    val context = LocalContext.current
    return remember(wasRequested, channelId, refresh) {
        val nm = NotificationManagerCompat.from(context)
        val granted =
            Build.VERSION.SDK_INT < SDK_TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val rationale =
            context.findActivity()?.let {
                Build.VERSION.SDK_INT >= SDK_TIRAMISU && ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.POST_NOTIFICATIONS)
            } ?: false
        notificationPermissionState(
            sdkInt = Build.VERSION.SDK_INT,
            granted = granted,
            canShowRationale = rationale,
            wasRequested = wasRequested,
            notificationsEnabled = nm.areNotificationsEnabled(),
            channelBlocked = nm.getNotificationChannel(channelId)?.importance == NotificationManager.IMPORTANCE_NONE,
        )
    }
}

/**
 * A slim banner that appears only while notifications cannot reach the user, and walks the fix: ask, explain
 * and ask again, or (when the system will not show the dialog) go to the right settings page. The state is
 * recomputed on every `ON_RESUME`, so coming back from settings clears the banner by itself.
 *
 * [wasRequested] and [onRequested] are the one persisted bit the permanent-denial rule needs (the app keeps
 * it in DataStore); the banner owns nothing else. Onboarding reuses [notificationPermissionState] directly.
 */
@Composable
fun NotificationPermissionBanner(
    wasRequested: Boolean,
    onRequested: () -> Unit,
    channelId: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val state = rememberNotificationPermissionState(wasRequested, channelId, refresh)
    var dismissed by rememberSaveable { mutableStateOf(false) }
    var explaining by rememberSaveable { mutableStateOf(false) }
    var unanswered by rememberSaveable { mutableIntStateOf(0) }

    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            unanswered = if (wasAnswered(context, granted)) 0 else unanswered + 1
            if (unanswered == 0 || unanswered >= MAX_UNANSWERED) onRequested()
            refresh++
        }
    val reduced = LocalReducedMotion.current

    AnimatedVisibility(
        visible = state != NotificationPermissionState.Granted && !dismissed,
        modifier = modifier,
        enter = if (reduced) fadeIn() else expandVertically() + fadeIn(),
        exit = if (reduced) fadeOut() else shrinkVertically() + fadeOut(),
    ) {
        val denied = state == NotificationPermissionState.PermanentlyDenied
        Surface(
            color = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Row(
                Modifier.padding(start = DesignTokens.Spacing.l, top = DesignTokens.Spacing.xs, bottom = DesignTokens.Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m),
            ) {
                Icon(Icons.Filled.Notifications, contentDescription = null, modifier = Modifier.size(DesignTokens.Size.icon))
                Text(
                    stringResource(if (denied) R.string.ds_notif_denied else R.string.ds_notif_ask),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        when (state) {
                            NotificationPermissionState.PermanentlyDenied -> context.startActivity(notificationSettingsIntent(context, channelId))
                            NotificationPermissionState.ShowRationale -> explaining = true
                            else -> launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    modifier = Modifier.heightIn(min = MIN_TARGET),
                ) {
                    Text(stringResource(if (denied) R.string.ds_notif_open_settings else R.string.ds_notif_allow))
                }
                IconButton(onClick = { dismissed = true }, modifier = Modifier.size(MIN_TARGET)) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.ds_notif_dismiss))
                }
            }
        }
    }

    if (explaining) {
        AlertDialog(
            onDismissRequest = { explaining = false },
            title = { Text(stringResource(R.string.ds_notif_rationale_title)) },
            text = { Text(stringResource(R.string.ds_notif_rationale_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        explaining = false
                        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    },
                ) { Text(stringResource(R.string.ds_notif_rationale_continue)) }
            },
            dismissButton = { TextButton(onClick = { explaining = false }) { Text(stringResource(R.string.ds_notif_rationale_cancel)) } },
        )
    }
}

private val MIN_TARGET = 48.dp

/** Android may refuse to show the dialog at all, which looks like closing it: after this many, offer settings. */
private const val MAX_UNANSWERED = 2

/**
 * Whether the dialog ended in a choice. Closing it (Back, or a tap outside) answers "not granted" as Deny does,
 * but leaves no rationale to show, so it must not be remembered as having asked: the next state would read as a
 * permanent refusal.
 */
internal fun wasAnswered(
    context: Context,
    granted: Boolean,
): Boolean =
    granted ||
        context.findActivity()?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.POST_NOTIFICATIONS) } == true

/**
 * The settings page that can actually fix it: the alerts channel's page when only that channel is silenced,
 * otherwise this app's notification page (NOT the generic app-details page, which buries the switch).
 */
fun notificationSettingsIntent(
    context: Context,
    channelId: String,
): Intent {
    val nm = NotificationManagerCompat.from(context)
    val channelOnly = nm.areNotificationsEnabled() && nm.getNotificationChannel(channelId)?.importance == NotificationManager.IMPORTANCE_NONE
    return if (channelOnly) {
        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
    } else {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
