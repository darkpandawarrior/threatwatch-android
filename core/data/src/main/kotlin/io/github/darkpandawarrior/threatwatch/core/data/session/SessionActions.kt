package io.github.darkpandawarrior.threatwatch.core.data.session

import io.github.darkpandawarrior.threatwatch.core.data.device.DeviceRegistrar
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sign in and out as the app means them. Signing out revokes this phone's push registration FIRST: the
 * revoke needs the signed-in session to authorise the call, and once the session is gone there is no way
 * to tell the server to stop sending. Features call this, never [SessionManager] directly.
 */
@Singleton
class SessionActions
    @Inject
    constructor(
        private val registrar: DeviceRegistrar,
        private val session: SessionManager,
    ) {
        suspend fun signOut() {
            registrar.revoke()
            session.signOut()
        }

        suspend fun signIn() = session.signIn()
    }
