package io.github.darkpandawarrior.threatwatch.push

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import io.github.darkpandawarrior.threatwatch.core.data.device.DeviceRegistrar
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertNotifier
import io.github.darkpandawarrior.threatwatch.core.data.push.NotificationChannelManager
import io.github.darkpandawarrior.threatwatch.core.data.push.PushContent
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

/**
 * Receives FCM callbacks (`exported=false`: other apps cannot start or bind it).
 *
 * [onNewToken] blocks on purpose: FCM calls it on a background thread and may not call it again, and
 * [DeviceRegistrar.onNewToken] only writes the token to DataStore and enqueues unique work, so it is local and
 * fast. Durability comes from that DataStore write plus WorkManager, not from this process staying alive.
 *
 * [onMessageReceived] blocks too: the alert is posted at once, then the call waits a few seconds at most for the
 * story titles while FCM keeps the process alive. It runs for data messages in every app state, and for notification messages only while the
 * app is in the foreground; in the background the system shows those itself and the tap arrives as launcher
 * extras (see `MainActivity`).
 */
@AndroidEntryPoint
class ThreatWatchMessagingService : FirebaseMessagingService() {
    @Inject lateinit var registrar: DeviceRegistrar

    @Inject lateinit var notifier: AlertNotifier

    @Inject lateinit var channels: NotificationChannelManager

    override fun onCreate() {
        super.onCreate()
        channels.ensureChannels()
    }

    override fun onNewToken(token: String) {
        runBlocking { registrar.onNewToken(token) }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val content = PushContent.from(message.notification?.title, message.notification?.body, message.data)
        if (content == null) {
            // Never log the payload: it is untrusted and may name a threat topic.
            Log.w(TAG, "Ignored a push without a valid subscription_id and window_id")
            return
        }
        runBlocking { notifier.deliver(content) }
    }

    private companion object {
        const val TAG = "ThreatWatchPush"
    }
}
