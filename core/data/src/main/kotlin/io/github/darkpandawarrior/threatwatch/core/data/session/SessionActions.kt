package io.github.darkpandawarrior.threatwatch.core.data.session

import io.github.darkpandawarrior.threatwatch.core.data.device.PushTokenStore
import io.github.darkpandawarrior.threatwatch.core.data.device.RegistrationLock
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertPoster
import io.github.darkpandawarrior.threatwatch.core.domain.DeviceRepository
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

/** Sign in and out as the app means them. Features call this, never [SessionManager] directly. */
@Singleton
class SessionActions
    @Inject
    constructor(
        private val devices: DeviceRepository,
        private val store: PushTokenStore,
        private val session: SessionManager,
        private val alerts: AlertPoster,
        private val registrations: RegistrationLock,
    ) {
        /**
         * Asks the server to stop sending to this phone, then ends the session. The order matters: the DELETE needs
         * the token the session holds. It gets [REVOKE_TIMEOUT] and one try, so being offline cannot block sign-out.
         * That time includes waiting for a registration that is already in flight, so that its device id is there
         * to revoke. The alerts on screen are taken down however the revoke went.
         *
         * A failed revoke is not queued for later. Without a session it could only get a 401, and after the next
         * sign-in the same FCM token has the same device id, so a late DELETE would remove the live registration.
         */
        suspend fun signOut() =
            withContext(NonCancellable) {
                val owner = Any()
                try {
                    withTimeoutOrNull(REVOKE_TIMEOUT) {
                        registrations.mutex.lock(owner)
                        devices.revoke()
                    }
                    session.signOut()
                    // Also after a failure, so the next sign-in registers again. After the session has ended, so a
                    // registration that outlived the wait cannot leave its mark behind.
                    store.clearRegistration()
                    alerts.clear()
                } finally {
                    if (registrations.mutex.holdsLock(owner)) registrations.mutex.unlock(owner)
                }
            }

        suspend fun signIn() = session.signIn()

        private companion object {
            val REVOKE_TIMEOUT = 5.seconds
        }
    }
