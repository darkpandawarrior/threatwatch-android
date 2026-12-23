package io.github.darkpandawarrior.threatwatch.core.data.session

import io.github.darkpandawarrior.threatwatch.core.data.device.PushTokenStore
import io.github.darkpandawarrior.threatwatch.core.data.device.RegistrationLock
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertPoster
import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionCache
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.domain.AssistantAccess
import io.github.darkpandawarrior.threatwatch.core.domain.ask.AskMemory
import io.github.darkpandawarrior.threatwatch.core.domain.ask.VisitLog
import io.github.darkpandawarrior.threatwatch.core.domain.DeviceRepository
import io.github.darkpandawarrior.threatwatch.core.network.auth.ApplicationScope
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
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
        private val news: NewsRepository,
        private val subscriptions: SubscriptionCache,
        private val ask: AskMemory,
        private val visits: VisitLog,
        private val assistant: AssistantAccess,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        /**
         * Asks the server to stop sending to this phone, then ends the session. The order matters: the DELETE needs
         * the token the session holds. It gets [REVOKE_TIMEOUT] and one try, so being offline cannot block sign-out.
         * That time includes waiting for a registration that is already in flight, so that its device id is there
         * to revoke. The alerts on screen are taken down however the revoke went.
         *
         * Then what was saved of the account is deleted. After the session has ended, so that nothing asked for
         * from there on carries a token.
         *
         * A registration that outlasts the wait is revoked after it lands, see [revokeWhenRegistered].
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
                    val token = session.currentToken()
                    session.signOut()
                    try {
                        alerts.clear()
                        news.clearCache()
                        subscriptions.clear()
                    } finally {
                        // What is remembered of this account, and its leave for the assistant, go even if a delete failed.
                        ask.forget()
                        assistant.setEnabled(false)
                        visits.forget()
                    }
                    if (registrations.mutex.holdsLock(owner)) {
                        // Also after a failure, so the next sign-in registers again.
                        store.clearRegistration()
                    } else {
                        // The registration may have landed by now, and its id is what the revoke needs: leave it stored.
                        revokeWhenRegistered(token)
                    }
                } finally {
                    if (registrations.mutex.holdsLock(owner)) registrations.mutex.unlock(owner)
                }
            }

        suspend fun signIn() = session.signIn()

        /**
         * A registration still in flight may yet succeed, and the server would keep a phone that has signed out. This
         * queues behind it for the lock and then revokes what it registered, with the token the session just gave up.
         * The lock is fair, so it also runs before any registration made after the next sign-in, which the same FCM
         * token would give the same device id. Kept in memory only: it is lost if the process dies first.
         */
        private fun revokeWhenRegistered(endedSessionToken: String?) {
            // Undispatched, so it is in the queue for the lock before sign-out returns.
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                registrations.mutex.withLock {
                    devices.revoke(endedSessionToken)
                    // The registration marked itself; after a failed revoke the next sign-in must still register again.
                    store.clearRegistration()
                }
            }
        }

        private companion object {
            val REVOKE_TIMEOUT = 5.seconds
        }
    }
