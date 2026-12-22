package io.github.darkpandawarrior.threatwatch.core.data.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.darkpandawarrior.threatwatch.core.data.R
import javax.inject.Inject
import javax.inject.Singleton

/** The notification channels the app declares. Ids are stable: a user's per-channel settings are keyed by them. */
object ThreatWatchChannels {
    /** Subscription alerts. Also the manifest's FCM default channel, so a push the system tray shows uses it. */
    const val ALERTS = "alerts"
    const val GENERAL = "general"
}

/**
 * One channel the host wants created. Ported from the kmp-toolkit feedback module's channel manager,
 * which is app-agnostic: the app names its channels and passes them in.
 */
data class NotificationChannelSpec(
    val id: String,
    val name: String,
    val description: String,
    val importance: Int = NotificationManager.IMPORTANCE_DEFAULT,
    val vibrate: Boolean = false,
)

/**
 * Registers [ThreatWatchChannels]. Idempotent (`createNotificationChannels` upserts by id), so it runs from
 * `Application.onCreate` and from the messaging service. A notification-payload push shown by the system
 * while the app is not running needs its channel to exist already, so it has to be created on an earlier launch.
 */
@Singleton
class NotificationChannelManager
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        fun ensureChannels() = createChannels(context, specs(context))

        companion object {
            fun specs(context: Context): List<NotificationChannelSpec> =
                listOf(
                    NotificationChannelSpec(
                        id = ThreatWatchChannels.ALERTS,
                        name = context.getString(R.string.channel_alerts_name),
                        description = context.getString(R.string.channel_alerts_description),
                        importance = NotificationManager.IMPORTANCE_HIGH,
                        vibrate = true,
                    ),
                    NotificationChannelSpec(
                        id = ThreatWatchChannels.GENERAL,
                        name = context.getString(R.string.channel_general_name),
                        description = context.getString(R.string.channel_general_description),
                    ),
                )

            fun createChannels(
                context: Context,
                channels: List<NotificationChannelSpec>,
            ) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannels(
                    channels.map { spec ->
                        NotificationChannel(spec.id, spec.name, spec.importance).apply {
                            description = spec.description
                            if (spec.vibrate) enableVibration(true)
                        }
                    },
                )
            }
        }
    }
