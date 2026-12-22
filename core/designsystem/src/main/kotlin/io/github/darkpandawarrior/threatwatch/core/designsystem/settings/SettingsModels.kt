package io.github.darkpandawarrior.threatwatch.core.designsystem.settings

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.darkpandawarrior.threatwatch.core.designsystem.R
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.ThemeMode

/** Which tab the app opens on. */
enum class StartScreen {
    Feed,
    Subscriptions,
    ;

    companion object {
        fun fromName(name: String?): StartScreen = entries.firstOrNull { it.name == name } ?: Feed
    }
}

/** How long the app may stay in the background before the app lock asks again. */
enum class LockAfter(
    val seconds: Int,
    @StringRes val label: Int,
) {
    Immediately(0, R.string.settings_lock_immediately),
    OneMinute(60, R.string.settings_lock_1_minute),
    FiveMinutes(300, R.string.settings_lock_5_minutes),
    FifteenMinutes(900, R.string.settings_lock_15_minutes),
    ;

    companion object {
        fun fromSeconds(seconds: Int): LockAfter = entries.firstOrNull { it.seconds == seconds } ?: OneMinute
    }
}

/** What a permission is doing right now. */
enum class PermissionStatus(
    @StringRes val label: Int,
) {
    Allowed(R.string.settings_status_allowed),

    /** Not granted. */
    Off(R.string.settings_status_off),

    /** Granted, but switched off in system settings. */
    Blocked(R.string.settings_status_blocked),

    /** This Android version does not have the permission. */
    NotUsed(R.string.settings_status_not_used),
}

/** [granted] is the runtime permission, and always true before Android 13, which has none. */
fun notificationStatus(
    granted: Boolean,
    appEnabled: Boolean,
    channelBlocked: Boolean,
): PermissionStatus =
    when {
        !granted -> PermissionStatus.Off
        !appEnabled || channelBlocked -> PermissionStatus.Blocked
        else -> PermissionStatus.Allowed
    }

/** The same, read from the platform. */
fun notificationStatus(
    context: Context,
    channelId: String,
): PermissionStatus {
    val manager = NotificationManagerCompat.from(context)
    return notificationStatus(
        granted =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED,
        appEnabled = manager.areNotificationsEnabled(),
        channelBlocked = manager.getNotificationChannel(channelId)?.importance == NotificationManager.IMPORTANCE_NONE,
    )
}

/** [read] now and again on every resume, because the user changes these things in system settings. */
@Composable
fun <T> rememberOnResume(read: (Context) -> T): T {
    val context = LocalContext.current
    var value by remember { mutableStateOf(read(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { value = read(context) }
    return value
}

/** Everything the Settings page shows. */
data class SettingsUi(
    val themeMode: ThemeMode,
    val wallpaperColors: Boolean,
    val compactCards: Boolean,
    val reduceMotion: Boolean,
    val startScreen: StartScreen,
    val appLock: Boolean,
    val lockAfter: LockAfter,
    val screenLockSet: Boolean,
    val notifications: PermissionStatus,
    val versionName: String,
)

/** Everything the user can do on it. */
sealed interface SettingsAction {
    data class Theme(val mode: ThemeMode) : SettingsAction

    data class WallpaperColors(val on: Boolean) : SettingsAction

    data class CompactCards(val on: Boolean) : SettingsAction

    data class ReduceMotion(val on: Boolean) : SettingsAction

    data class Start(val screen: StartScreen) : SettingsAction

    data class AppLock(val on: Boolean) : SettingsAction

    data class LockDelay(val after: LockAfter) : SettingsAction

    data object NotificationSettings : SettingsAction

    data object ChannelSettings : SettingsAction

    data object SecuritySettings : SettingsAction

    data object Privacy : SettingsAction

    data object Licences : SettingsAction

    data object ShowIntro : SettingsAction
}
