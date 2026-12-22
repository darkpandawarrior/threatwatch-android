package io.github.darkpandawarrior.threatwatch.core.data.push

import android.util.Log
import io.github.darkpandawarrior.threatwatch.core.data.device.DeviceRegistrar
import io.github.darkpandawarrior.threatwatch.core.data.device.PushTokenStore
import io.github.darkpandawarrior.threatwatch.core.network.auth.ApplicationScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Reads the current FCM token. An interface, which keeps Firebase out of this module and its unit tests. */
fun interface FcmTokenFetcher {
    suspend fun fetch(): String
}

/**
 * Covers the case `onNewToken` does not: the first launch after install (FCM may have issued the token before
 * the app could observe it) and any launch where the callback was missed. It registers ONLY when the token
 * differs from the one already stored: handing the registrar the same token again would restart a registration
 * that is already running (the work is unique and REPLACE). Failures are logged and swallowed: with the
 * placeholder Firebase project, or on a device without Play services, there is simply no token to read.
 */
@Singleton
class PushBootstrap
    @Inject
    constructor(
        private val fetcher: FcmTokenFetcher,
        private val store: PushTokenStore,
        private val registrar: DeviceRegistrar,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        fun start() {
            scope.launch {
                // Firebase's first call takes locks the main thread can wait on, so it waits for the first frame.
                delay(AFTER_FIRST_FRAME_MS)
                run()
            }
        }

        internal suspend fun run() {
            try {
                val token = fetcher.fetch()
                if (token.isNotBlank() && token != store.snapshot().latestToken) registrar.onNewToken(token)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The exception class only: the message of a Firebase failure can carry project identifiers.
                Log.w(TAG, "Could not read the FCM token (${e.javaClass.simpleName}); push registration waits for onNewToken")
            }
        }

        private companion object {
            const val TAG = "PushBootstrap"
            const val AFTER_FIRST_FRAME_MS = 3_000L
        }
    }
