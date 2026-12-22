package io.github.darkpandawarrior.threatwatch.core.designsystem.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.R

/** The licences of what ships in the app. Add a line here and in THIRD_PARTY_NOTICES.md when a library is added. */
@Composable
fun LicencesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsPage(title = stringResource(R.string.licences_title), onBack = onBack, modifier = modifier) {
        Licence(R.string.licences_apache, R.string.licences_apache_list, R.string.licences_apache_link)
        Licence(R.string.licences_android_sdk, R.string.licences_android_sdk_list, R.string.licences_android_sdk_link)
        Licence(R.string.licences_mit, R.string.licences_mit_list, R.string.licences_mit_link)
        Licence(R.string.licences_bsd, R.string.licences_bsd_list, R.string.licences_bsd_link)
        Licence(R.string.licences_mpl, R.string.licences_mpl_list, R.string.licences_mpl_link)
    }
}

@Composable
private fun Licence(
    name: Int,
    libraries: Int,
    link: Int,
) {
    Column(
        Modifier.padding(horizontal = DesignTokens.Spacing.screen, vertical = DesignTokens.Spacing.m),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
    ) {
        Text(stringResource(name), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        Text(stringResource(libraries), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(link), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
