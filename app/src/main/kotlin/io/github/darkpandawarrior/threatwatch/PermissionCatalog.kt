package io.github.darkpandawarrior.threatwatch

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import io.github.darkpandawarrior.threatwatch.core.data.push.ThreatWatchChannels
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.PermissionRow
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.PermissionStatus
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.notificationStatus

/**
 * Every permission the shipped app requests, and why. The "Privacy and permissions" page lists these, and
 * ManifestPolicyTest holds the list equal to the merged release manifest, so a permission a library adds fails the
 * build until it is either removed in the manifest or explained here.
 */
internal object PermissionCatalog {
    /** [sinceSdk] is the Android version that introduced the permission; older versions do not know it. */
    data class Entry(
        val name: String,
        @StringRes val title: Int,
        @StringRes val reason: Int,
        val sinceSdk: Int = 0,
    )

    fun entries(packageName: String): List<Entry> =
        listOf(
            Entry(Manifest.permission.POST_NOTIFICATIONS, R.string.perm_notifications_title, R.string.perm_notifications_reason, sinceSdk = 33),
            // The two below come with androidx.biometric, for the app lock.
            Entry(Manifest.permission.USE_BIOMETRIC, R.string.perm_biometric_title, R.string.perm_biometric_reason, sinceSdk = 28),
            @Suppress("DEPRECATION")
            Entry(Manifest.permission.USE_FINGERPRINT, R.string.perm_fingerprint_title, R.string.perm_fingerprint_reason),
            Entry(Manifest.permission.INTERNET, R.string.perm_internet_title, R.string.perm_internet_reason),
            Entry(Manifest.permission.ACCESS_NETWORK_STATE, R.string.perm_network_state_title, R.string.perm_network_state_reason),
            Entry("com.google.android.c2dm.permission.RECEIVE", R.string.perm_push_title, R.string.perm_push_reason),
            Entry(Manifest.permission.WAKE_LOCK, R.string.perm_wake_lock_title, R.string.perm_wake_lock_reason),
            Entry(Manifest.permission.RECEIVE_BOOT_COMPLETED, R.string.perm_boot_title, R.string.perm_boot_reason),
            Entry(Manifest.permission.FOREGROUND_SERVICE, R.string.perm_foreground_title, R.string.perm_foreground_reason, sinceSdk = 28),
            Entry("com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE", R.string.perm_referrer_title, R.string.perm_referrer_reason),
            // Comes with ML Kit: how the app reaches the model the phone holds, in Google's AICore.
            Entry("com.google.android.apps.aicore.service.BIND_SERVICE", R.string.perm_aicore_title, R.string.perm_aicore_reason),
            Entry("$packageName.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION", R.string.perm_internal_title, R.string.perm_internal_reason),
        )
}

/** The catalogue as the privacy page shows it, with what each permission is doing on this phone right now. */
internal fun permissionRows(context: Context): List<PermissionRow> =
    PermissionCatalog.entries(context.packageName).map { entry ->
        val status =
            when {
                // Also before Android 13, where there is no permission but the app can still be switched off.
                entry.name == Manifest.permission.POST_NOTIFICATIONS -> notificationStatus(context, ThreatWatchChannels.ALERTS)
                Build.VERSION.SDK_INT < entry.sinceSdk -> PermissionStatus.NotUsed
                ContextCompat.checkSelfPermission(context, entry.name) == PackageManager.PERMISSION_GRANTED -> PermissionStatus.Allowed
                else -> PermissionStatus.Off
            }
        PermissionRow(entry.name, context.getString(entry.title), context.getString(entry.reason), status)
    }
