package io.github.darkpandawarrior.threatwatch.core.designsystem.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.R
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.CollapsibleSection
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpIconButton
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpItem
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThemeMode

private enum class Group { Appearance, Start, Notifications, Security, Privacy, About }

/**
 * The user's settings, grouped. A closed group shows its current value, so the page reads as a summary. It lives
 * outside the debug tab on purpose: a setting a user needs cannot sit in a screen release builds do not have.
 */
@Composable
fun SettingsScreen(
    ui: SettingsUi,
    onAction: (SettingsAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    quickSettings: @Composable () -> Unit = {},
) {
    var open by rememberSaveable { mutableStateOf(listOf(Group.Appearance)) }

    @Composable
    fun group(
        group: Group,
        title: Int,
        summary: String?,
        content: @Composable ColumnScope.() -> Unit,
    ) {
        CollapsibleSection(
            title = stringResource(title),
            expanded = group in open,
            onExpandedChange = { expand -> open = if (expand) open + group else open - group },
            summary = summary,
        ) {
            Column(
                Modifier.padding(bottom = DesignTokens.Spacing.m),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
                content = content,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }

    val themes =
        listOf(
            ThemeMode.System to stringResource(R.string.settings_theme_system),
            ThemeMode.Dark to stringResource(R.string.settings_theme_dark),
            ThemeMode.Light to stringResource(R.string.settings_theme_light),
        )
    val densities =
        listOf(
            false to stringResource(R.string.settings_density_comfortable),
            true to stringResource(R.string.settings_density_compact),
        )
    val motions =
        listOf(
            false to stringResource(R.string.settings_motion_system),
            true to stringResource(R.string.settings_motion_reduced),
        )
    val starts =
        listOf(
            StartScreen.Feed to stringResource(R.string.settings_start_feed),
            StartScreen.Subscriptions to stringResource(R.string.settings_start_subscriptions),
        )
    val lockOn = ui.appLock && ui.screenLockSet

    SettingsPage(
        title = stringResource(R.string.settings_title),
        onBack = onBack,
        modifier = modifier,
        actions = {
            HelpIconButton(
                title = stringResource(R.string.settings_title),
                items = listOf(HelpItem(stringResource(R.string.settings_help_heading), stringResource(R.string.settings_help_body))),
            )
        },
    ) {
        group(Group.Appearance, R.string.settings_group_appearance, themes.first { it.first == ui.themeMode }.second) {
            SegmentedChoice(stringResource(R.string.settings_theme), themes, ui.themeMode) { onAction(SettingsAction.Theme(it)) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SwitchRow(
                    title = stringResource(R.string.settings_wallpaper),
                    detail = stringResource(R.string.settings_wallpaper_detail),
                    checked = ui.wallpaperColors,
                ) { onAction(SettingsAction.WallpaperColors(it)) }
            }
            SegmentedChoice(stringResource(R.string.settings_density), densities, ui.compactCards) { onAction(SettingsAction.CompactCards(it)) }
            SegmentedChoice(stringResource(R.string.settings_motion), motions, ui.reduceMotion) { onAction(SettingsAction.ReduceMotion(it)) }
            Detail(stringResource(R.string.settings_motion_detail))
        }
        group(Group.Start, R.string.settings_group_start, starts.first { it.first == ui.startScreen }.second) {
            SegmentedChoice(stringResource(R.string.settings_start_label), starts, ui.startScreen) { onAction(SettingsAction.Start(it)) }
            Detail(stringResource(R.string.settings_start_detail))
        }
        val alerts = stringResource(R.string.settings_alerts_state, stringResource(ui.notifications.label))
        group(Group.Notifications, R.string.settings_group_notifications, alerts) {
            Text(alerts, Modifier.padding(horizontal = DesignTokens.Spacing.screen), style = MaterialTheme.typography.bodyLarge)
            PageButton(R.string.settings_notification_settings) { onAction(SettingsAction.NotificationSettings) }
            PageButton(R.string.settings_channel_settings) { onAction(SettingsAction.ChannelSettings) }
            quickSettings()
        }
        group(Group.Security, R.string.settings_group_security, stringResource(if (lockOn) R.string.settings_lock_on else R.string.settings_lock_off)) {
            SwitchRow(
                title = stringResource(R.string.settings_lock),
                detail = stringResource(R.string.settings_lock_detail),
                checked = lockOn,
                enabled = ui.screenLockSet,
            ) { onAction(SettingsAction.AppLock(it)) }
            if (!ui.screenLockSet) {
                Detail(stringResource(R.string.settings_lock_no_screen_lock))
                PageButton(R.string.settings_security_settings) { onAction(SettingsAction.SecuritySettings) }
            }
            if (lockOn) {
                Label(stringResource(R.string.settings_lock_after))
                Column(Modifier.selectableGroup()) {
                    LockAfter.entries.forEach { after ->
                        RadioRow(stringResource(after.label), selected = after == ui.lockAfter) { onAction(SettingsAction.LockDelay(after)) }
                    }
                }
            }
        }
        group(Group.Privacy, R.string.settings_group_privacy, null) {
            Detail(stringResource(R.string.settings_privacy_detail))
            PageButton(R.string.settings_privacy_open) { onAction(SettingsAction.Privacy) }
        }
        val version = stringResource(R.string.settings_version, ui.versionName)
        group(Group.About, R.string.settings_group_about, version) {
            Text(version, Modifier.padding(horizontal = DesignTokens.Spacing.screen), style = MaterialTheme.typography.bodyLarge)
            PageButton(R.string.settings_licences) { onAction(SettingsAction.Licences) }
            PageButton(R.string.settings_intro) { onAction(SettingsAction.ShowIntro) }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(
        text,
        Modifier.padding(horizontal = DesignTokens.Spacing.screen),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Detail(text: String) {
    Text(
        text,
        Modifier.padding(horizontal = DesignTokens.Spacing.screen),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> SegmentedChoice(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Label(label)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = DesignTokens.Spacing.screen)) {
        options.forEachIndexed { index, (value, text) ->
            SegmentedButton(
                selected = value == selected,
                onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                // No check mark: at large font sizes it would squeeze the label out.
                icon = {},
            ) { Text(text) }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    detail: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 48.dp)
            .padding(horizontal = DesignTokens.Spacing.screen, vertical = DesignTokens.Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun RadioRow(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = DesignTokens.Spacing.screen),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
internal fun PageButton(
    label: Int,
    onClick: () -> Unit,
) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(horizontal = DesignTokens.Spacing.screen).heightIn(min = 48.dp)) {
        Text(stringResource(label))
    }
}
