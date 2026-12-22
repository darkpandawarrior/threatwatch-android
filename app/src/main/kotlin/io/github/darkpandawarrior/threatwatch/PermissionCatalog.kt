package io.github.darkpandawarrior.threatwatch

import android.Manifest
import androidx.annotation.StringRes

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
            Entry(Manifest.permission.INTERNET, R.string.perm_internet_title, R.string.perm_internet_reason),
            Entry(Manifest.permission.ACCESS_NETWORK_STATE, R.string.perm_network_state_title, R.string.perm_network_state_reason),
            Entry("com.google.android.c2dm.permission.RECEIVE", R.string.perm_push_title, R.string.perm_push_reason),
            Entry(Manifest.permission.WAKE_LOCK, R.string.perm_wake_lock_title, R.string.perm_wake_lock_reason),
            Entry(Manifest.permission.RECEIVE_BOOT_COMPLETED, R.string.perm_boot_title, R.string.perm_boot_reason),
            Entry(Manifest.permission.FOREGROUND_SERVICE, R.string.perm_foreground_title, R.string.perm_foreground_reason, sinceSdk = 28),
            Entry("com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE", R.string.perm_referrer_title, R.string.perm_referrer_reason),
            Entry("$packageName.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION", R.string.perm_internal_title, R.string.perm_internal_reason),
        )
}
