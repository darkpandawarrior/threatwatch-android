package io.github.darkpandawarrior.threatwatch

import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.darkpandawarrior.threatwatch.ask.AssistantSettings
import io.github.darkpandawarrior.threatwatch.ask.AssistantViewModel
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.darkpandawarrior.threatwatch.core.data.push.ThreatWatchChannels
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.LicencesScreen
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.LockAfter
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.PrivacyScreen
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.SettingsAction
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.SettingsScreen
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.SettingsUi
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.StartScreen
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.notificationStatus
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.rememberOnResume
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThemeMode
import io.github.darkpandawarrior.threatwatch.tile.AddTileButton

/** Settings and the two pages under it: the screens are stateless, and this hands them the platform. */
internal fun NavGraphBuilder.settingsGraph(
    navController: NavController,
    shell: ShellViewModel,
    onLockChange: (Boolean) -> Unit,
) {
    composable<SettingsRoute> {
        val context = LocalContext.current
        val loaded by shell.prefs.collectAsStateWithLifecycle()
        val prefs = loaded ?: return@composable
        val assistant: AssistantViewModel = hiltViewModel()
        val model by assistant.model.collectAsStateWithLifecycle()
        val functionsOn by assistant.functionsOn.collectAsStateWithLifecycle()
        LifecycleResumeEffect(assistant) {
            assistant.refresh()
            onPauseOrDispose {}
        }
        SettingsScreen(
            ui =
                SettingsUi(
                    themeMode = ThemeMode.fromName(prefs.themeMode),
                    wallpaperColors = prefs.wallpaperColors,
                    compactCards = prefs.compactCards,
                    reduceMotion = prefs.reduceMotion,
                    startScreen = StartScreen.fromName(prefs.startScreen),
                    appLock = prefs.appLock,
                    lockAfter = LockAfter.fromSeconds(prefs.lockAfterSeconds),
                    screenLockSet = rememberOnResume(::isScreenLockSet),
                    notifications = rememberOnResume { notificationStatus(it, ThreatWatchChannels.ALERTS) },
                    versionName = BuildConfig.VERSION_NAME,
                ),
            onAction = { action ->
                when (action) {
                    is SettingsAction.AppLock -> onLockChange(action.on)
                    SettingsAction.NotificationSettings -> context.open(appNotificationSettings(context))
                    SettingsAction.ChannelSettings ->
                        context.open(
                            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                .putExtra(Settings.EXTRA_CHANNEL_ID, ThreatWatchChannels.ALERTS),
                        )
                    SettingsAction.SecuritySettings -> context.open(Intent(Settings.ACTION_SECURITY_SETTINGS))
                    SettingsAction.Privacy -> navController.navigate(PrivacyRoute) { launchSingleTop = true }
                    SettingsAction.Licences -> navController.navigate(LicencesRoute) { launchSingleTop = true }
                    SettingsAction.ShowIntro -> {
                        navController.popBackStack()
                        shell.onShowIntroAgain()
                    }
                    else -> shell.onSettings(action)
                }
            },
            onBack = { navController.navigateUp() },
            quickSettings = { AddTileButton(Modifier.padding(horizontal = DesignTokens.Spacing.screen)) },
            assistant = {
                AssistantSettings(
                    model = model,
                    functionsSupported = assistant.functionsSupported,
                    functionsOn = functionsOn,
                    onDownload = assistant::download,
                    onFunctions = assistant::setFunctions,
                )
            },
        )
    }
    composable<PrivacyRoute> {
        val context = LocalContext.current
        val loaded by shell.prefs.collectAsStateWithLifecycle()
        val screenLockSet = rememberOnResume(::isScreenLockSet)
        PrivacyScreen(
            permissions = rememberOnResume(::permissionRows),
            appLockOn = loaded?.appLock == true && screenLockSet,
            onOpenAppSettings = {
                context.open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            },
            onOpenNotificationSettings = { context.open(appNotificationSettings(context)) },
            onBack = { navController.navigateUp() },
        )
    }
    composable<LicencesRoute> { LicencesScreen(onBack = { navController.navigateUp() }) }
}

private fun isScreenLockSet(context: Context): Boolean = context.getSystemService(KeyguardManager::class.java).isDeviceSecure

private fun appNotificationSettings(context: Context): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

/** Some phones lack a settings screen; a dead button is better than a crash. */
private fun Context.open(intent: Intent) {
    runCatching { startActivity(intent) }
}
