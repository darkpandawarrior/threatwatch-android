package io.github.darkpandawarrior.threatwatch.core.data.push

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.darkpandawarrior.threatwatch.core.data.R
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import javax.inject.Inject
import javax.inject.Singleton

/** Posts an alert. The debug screen's tests fake it instead of using a real notification manager. */
fun interface AlertPoster {
    /** True when a notification was handed to the system. */
    fun post(content: PushContent): Boolean

    /** [post], then whatever more detail the alert can be given. The alert is out before anything slow starts. */
    suspend fun deliver(content: PushContent): Boolean = post(content)
}

/**
 * Shows the notification for one push. The FCM service and the debug screen's "fire a seeded push" button
 * both call [post], so testing by hand runs the shipping code.
 *
 * The tap opens the app's launcher activity with `threatwatch://alerts/{subscription}/{window}` as data, so
 * this module needs no `:app` class. The notification id AND the PendingIntent request code come from the
 * window id: a constant would make two windows share one PendingIntent, and the second tap would open the
 * first window. The PendingIntent is immutable (a lint error otherwise) and the notification hides its
 * content on the lock screen behind a generic public version, because the text names a threat topic.
 */
@Singleton
class AlertNotifier
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : AlertPoster {
        /** Where a tap goes. Overridable in tests, which have no launcher activity to resolve. */
        internal var launchIntent: () -> Intent? = { context.packageManager.getLaunchIntentForPackage(context.packageName) }

        /** False when it could not be shown (permission off, no launcher). */
        override fun post(content: PushContent): Boolean {
            val manager = NotificationManagerCompat.from(context)
            val permitted =
                Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!permitted || !manager.areNotificationsEnabled()) return false
            val notification = build(content) ?: return false
            manager.notify(idFor(content.target), notification)
            return true
        }

        internal fun build(content: PushContent) = launchIntent()?.let { launch ->
            val target = content.target
            val tap =
                PendingIntent.getActivity(
                    context,
                    idFor(target),
                    launch.apply {
                        data = AlertLinks.uri(target)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            val title = content.title ?: context.getString(R.string.alert_default_title)
            val body = content.body ?: context.getString(R.string.alert_default_body)
            val countLabel =
                content.matchedCount.takeIf { it > 0 }?.let { context.resources.getQuantityString(R.plurals.alert_new_stories, it, it) }
            val public =
                NotificationCompat.Builder(context, ThreatWatchChannels.ALERTS)
                    .setSmallIcon(R.drawable.ic_stat_alert)
                    .setContentTitle(context.getString(R.string.alert_public_title))
                    .setContentText(context.getString(R.string.alert_public_body))
                    .build()
            NotificationCompat.Builder(context, ThreatWatchChannels.ALERTS)
                .setSmallIcon(R.drawable.ic_stat_alert)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .apply { countLabel?.let(::setSubText) }
                .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(public)
                .setContentIntent(tap)
                .setAutoCancel(true)
                .build()
        }

        internal companion object {
            /** One id per window: notification id and PendingIntent request code. */
            fun idFor(target: AlertTarget): Int = target.windowId.hashCode()
        }
    }
