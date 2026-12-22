package io.github.darkpandawarrior.threatwatch.push

import android.content.Intent
import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import io.github.darkpandawarrior.threatwatch.core.data.device.DeviceRegistrar
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertNotifier
import io.github.darkpandawarrior.threatwatch.core.data.push.NotificationChannelManager
import io.github.darkpandawarrior.threatwatch.core.data.push.PushContent
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionFlagStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

/**
 * Receives FCM callbacks (`exported=false`: other apps cannot start or bind it).
 *
 * [onNewToken] blocks on purpose: FCM calls it on a background thread and may not call it again, and
 * [DeviceRegistrar.onNewToken] only writes the token to DataStore and enqueues unique work, so it is local and
 * fast. Durability comes from that DataStore write plus WorkManager, not from this process staying alive.
 *
 * [onMessageReceived] posts the alert and returns: FCM delivers one message at a time, so anything waited for
 * here would delay the next alert in a burst. The story titles are added by WorkManager afterwards. It runs for
 * data messages in every app state, and for notification messages only while the app is in the foreground; in
 * the background the Firebase SDK shows those itself and the tap arrives as launcher extras (see `MainActivity`).
 *
 * No push is shown to a signed-out user. [handleIntent] is where the SDK receives every message, so dropping one
 * there covers the notification messages it would have shown without calling us. That needs the manifest to turn
 * notification delegation off, or Google Play services shows some of them without starting the app at all.
 */
@AndroidEntryPoint
class ThreatWatchMessagingService : FirebaseMessagingService() {
    @Inject lateinit var registrar: DeviceRegistrar

    @Inject lateinit var notifier: AlertNotifier

    @Inject lateinit var channels: NotificationChannelManager

    @Inject lateinit var session: SessionFlagStore

    override fun onCreate() {
        super.onCreate()
        channels.ensureChannels()
    }

    override fun handleIntent(intent: Intent) {
        if (intent.action in MESSAGE_ACTIONS && runBlocking { session.signedOut.first() }) return
        super.handleIntent(intent)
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
        notifier.deliver(content)
    }

    private companion object {
        const val TAG = "ThreatWatchPush"

        /** The broadcasts that carry a message. A new token arrives under another action and is always taken. */
        val MESSAGE_ACTIONS = setOf("com.google.android.c2dm.intent.RECEIVE", "com.google.firebase.messaging.RECEIVE_DIRECT_BOOT")
    }
}
