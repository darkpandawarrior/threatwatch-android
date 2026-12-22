package io.github.darkpandawarrior.threatwatch.core.data.session

import io.github.darkpandawarrior.threatwatch.core.data.device.DeviceRegistrar
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import javax.inject.Inject
import javax.inject.Singleton

/**
 * App-level sign in and sign out. Signing out revokes this phone's push registration first: the revoke
 * call needs the session to authorise it, and without it the server cannot be told to stop sending.
 * Features sign in and out through this, not through [SessionManager].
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
