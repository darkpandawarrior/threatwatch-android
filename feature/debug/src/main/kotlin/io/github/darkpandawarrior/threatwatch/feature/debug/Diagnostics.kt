package io.github.darkpandawarrior.threatwatch.feature.debug

import android.content.Context
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import io.github.darkpandawarrior.threatwatch.core.data.push.ThreatWatchChannels

/**
 * What to paste into a bug report. Only these lines: it takes no token, id or header, so none can end up in it.
 * Needs no permission.
 */
internal fun diagnostics(
    context: Context,
    isFake: Boolean,
    lastStatus: Int?,
): String {
    val notifications = NotificationManagerCompat.from(context)
    val channel = notifications.getNotificationChannelCompat(ThreatWatchChannels.ALERTS)
    val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
    return listOf(
        "ThreatWatch diagnostics",
        "app: $version (${if (isFake) "fake" else "live"})",
        "android: API ${Build.VERSION.SDK_INT}",
        "model: ${Build.MODEL}",
        "notifications: ${if (notifications.areNotificationsEnabled()) "on" else "off"}",
        "alert channel: " +
            when (channel?.importance) {
                null -> "missing"
                NotificationManagerCompat.IMPORTANCE_NONE -> "blocked"
                else -> "importance ${channel.importance}"
            },
        "last HTTP status: ${lastStatus ?: "none"}",
    ).joinToString("\n")
}
