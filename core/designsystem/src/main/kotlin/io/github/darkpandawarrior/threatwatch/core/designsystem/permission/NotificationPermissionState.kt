package io.github.darkpandawarrior.threatwatch.core.designsystem.permission

/** Where the user stands on notifications, reduced to what the UI must decide. */
enum class NotificationPermissionState {
    /** Notifications can be shown. */
    Granted,

    /** Never asked: the system dialog can be shown. */
    CanAsk,

    /** Asked and refused once: explain why first, then the dialog can be shown again. */
    ShowRationale,

    /** The dialog will not appear again (or the permission is not the problem): only system settings can fix it. */
    PermanentlyDenied,
}

const val SDK_TIRAMISU = 33

/**
 * Pure so the truth table is a unit test. Android reports "denied" and "never asked" the same way
 * (`shouldShowRequestPermissionRationale` is false for both), so the permanent denial is recognised as:
 * requested before, not granted, and no rationale offered.
 *
 * - [granted]: the runtime permission (Android 13+); ignored below 33, where it does not exist.
 * - [notificationsEnabled]: `NotificationManagerCompat.areNotificationsEnabled()`: the user's per-app switch,
 *   which can be off even when the permission is granted.
 * - [channelBlocked]: the alerts channel is at `IMPORTANCE_NONE`: the user silenced exactly this channel.
 *
 * Granted but silenced is [NotificationPermissionState.PermanentlyDenied] too: the dialog cannot help, settings can.
 */
fun notificationPermissionState(
    sdkInt: Int,
    granted: Boolean,
    canShowRationale: Boolean,
    wasRequested: Boolean,
    notificationsEnabled: Boolean,
    channelBlocked: Boolean,
): NotificationPermissionState {
    val deliverable = notificationsEnabled && !channelBlocked
    return when {
        sdkInt < SDK_TIRAMISU || granted ->
            if (deliverable) NotificationPermissionState.Granted else NotificationPermissionState.PermanentlyDenied
        canShowRationale -> NotificationPermissionState.ShowRationale
        wasRequested -> NotificationPermissionState.PermanentlyDenied
        else -> NotificationPermissionState.CanAsk
    }
}
