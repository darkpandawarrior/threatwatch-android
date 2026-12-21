package io.github.darkpandawarrior.threatwatch.core.designsystem.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.R
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpIconButton
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpItem
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThemeMode

/**
 * The user's settings in a bottom sheet: theme (single choice), a way back to the intro, and the version. It lives
 * outside the debug tab on purpose: a setting a user needs cannot sit in a screen release builds do not have.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    onShowIntro: () -> Unit,
    versionName: String,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SettingsContent(themeMode, onThemeMode, onShowIntro, versionName)
    }
}

/** The sheet's body, separate so a test or a screenshot can show it without the sheet's window. */
@Composable
fun SettingsContent(
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    onShowIntro: () -> Unit,
    versionName: String,
    modifier: Modifier = Modifier,
) {
    val options =
        listOf(
            ThemeMode.System to stringResource(R.string.settings_theme_system),
            ThemeMode.Dark to stringResource(R.string.settings_theme_dark),
            ThemeMode.Light to stringResource(R.string.settings_theme_light),
        )
    Column(
        modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = DesignTokens.Spacing.xxl).padding(bottom = DesignTokens.Spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.l),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            HelpIconButton(
                title = stringResource(R.string.settings_title),
                items = listOf(HelpItem(stringResource(R.string.settings_help_heading), stringResource(R.string.settings_help_body))),
            )
        }
        Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (mode, label) ->
                SegmentedButton(
                    selected = mode == themeMode,
                    onClick = { onThemeMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                ) { Text(label) }
            }
        }
        OutlinedButton(onClick = onShowIntro, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_intro)) }
        Text(stringResource(R.string.settings_version, versionName), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
