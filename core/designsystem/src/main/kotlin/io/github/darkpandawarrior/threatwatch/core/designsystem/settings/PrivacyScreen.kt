package io.github.darkpandawarrior.threatwatch.core.designsystem.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.R
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StatusPill
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StatusTone

/** One permission as the page shows it. [name] is the platform name, so it can be checked against system tools. */
data class PermissionRow(
    val name: String,
    val title: String,
    val reason: String,
    val status: PermissionStatus,
)

/** Every permission the app holds, with its reason and live state, and the protections in force. */
@Composable
fun PrivacyScreen(
    permissions: List<PermissionRow>,
    appLockOn: Boolean,
    onOpenAppSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsPage(title = stringResource(R.string.settings_group_privacy), onBack = onBack, modifier = modifier) {
        Heading(R.string.privacy_permissions)
        permissions.forEach { PermissionItem(it) }
        Column(Modifier.padding(vertical = DesignTokens.Spacing.m), verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
            PageButton(R.string.settings_notification_settings, onOpenNotificationSettings)
            PageButton(R.string.privacy_app_settings, onOpenAppSettings)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Heading(R.string.privacy_protections)
        listOf(
            R.string.privacy_protect_ads,
            R.string.privacy_protect_backup,
            R.string.privacy_protect_https,
            R.string.privacy_protect_screen,
            R.string.privacy_protect_lock_screen,
            R.string.privacy_protect_token,
            if (appLockOn) R.string.settings_lock_on else R.string.settings_lock_off,
            R.string.privacy_shared,
            R.string.privacy_registration,
            R.string.privacy_model,
            R.string.privacy_assistant,
        ).forEach {
            Text(
                stringResource(it),
                Modifier.padding(horizontal = DesignTokens.Spacing.screen, vertical = DesignTokens.Spacing.xs),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun Heading(title: Int) {
    Text(
        stringResource(title),
        Modifier.padding(horizontal = DesignTokens.Spacing.screen, vertical = DesignTokens.Spacing.s).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
private fun PermissionItem(row: PermissionRow) {
    Column(
        // One stop for TalkBack: title, state, reason.
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = DesignTokens.Spacing.screen, vertical = DesignTokens.Spacing.s),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
    ) {
        Text(row.title, style = MaterialTheme.typography.bodyLarge)
        StatusPill(stringResource(row.status.label), row.status.tone())
        Text(row.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(row.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun PermissionStatus.tone(): StatusTone =
    when (this) {
        PermissionStatus.Allowed -> StatusTone.Success
        PermissionStatus.Off -> StatusTone.Neutral
        PermissionStatus.Blocked -> StatusTone.Warning
        PermissionStatus.NotUsed -> StatusTone.Neutral
    }
