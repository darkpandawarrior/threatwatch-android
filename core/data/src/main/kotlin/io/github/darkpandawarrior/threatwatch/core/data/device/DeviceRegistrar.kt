package io.github.darkpandawarrior.threatwatch.core.data.device

import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.network.auth.ApplicationScope
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/** Hands work to the OS scheduler. An interface so the registrar can be tested without WorkManager. */
interface DeviceWorkScheduler {
    /** Unique, REPLACE: a newer token supersedes a run that has not finished. */
    fun enqueueRegister()

    fun enqueueRevoke(deviceId: String)
}

/**
 * Entry points for the app: FCM's `onNewToken` calls [onNewToken]; sign-out calls [revoke] before it
 * signs out. Sign-in is handled by [SessionObserver], which calls [onSignedIn].
 */
@Singleton
class DeviceRegistrar
    @Inject
    constructor(
        private val store: PushTokenStore,
        private val scheduler: DeviceWorkScheduler,
    ) {
        /** Persist first (the callback may not repeat), then schedule: the work reads the token from the store. */
        suspend fun onNewToken(token: String) {
            store.setLatestToken(token)
            scheduler.enqueueRegister()
        }

        suspend fun onSignedIn() {
            if (store.snapshot().isPending) scheduler.enqueueRegister()
        }

        /**
         * Forgets the registration locally at once and revokes it on the server in the background. The token
         * stays pending, so the next sign-in registers a fresh device. Call it while still signed in.
         */
        suspend fun revoke() {
            val id = store.snapshot().deviceId ?: return
            withContext(NonCancellable) {
                store.clearRegistration()
                scheduler.enqueueRevoke(id)
            }
        }
    }

/** What one run of the background job concluded. */
enum class DeviceRun { Done, SkippedSignedOut, Retry, GaveUp }

/** The logic of the two workers, free of WorkManager so it runs in plain unit tests. */
@Singleton
class DeviceRegistrationRunner
    @Inject
    constructor(
        private val session: SessionManager,
        private val store: PushTokenStore,
        private val devices: DeviceRepositoryImpl,
    ) {
        suspend fun register(): DeviceRun {
            // Signed out: finish. Retrying would spin against a 401; SessionObserver re-enqueues on sign-in.
            if (session.state.value !is SessionState.SignedIn) return DeviceRun.SkippedSignedOut
            val state = store.snapshot()
            val token = state.latestToken
            if (token == null || !state.isPending) return DeviceRun.Done
            return when (val result = devices.register(token)) {
                is Outcome.Success -> {
                    // The server has it: record that even if this run is being cancelled by a newer token.
                    withContext(NonCancellable) { store.markRegistered(token, result.value.id) }
                    DeviceRun.Done
                }
                is Outcome.Failure -> result.error.toRun()
            }
        }

        suspend fun revoke(deviceId: String): DeviceRun =
            when (val result = devices.revokeById(deviceId)) {
                is Outcome.Success -> DeviceRun.Done
                is Outcome.Failure -> result.error.toRun()
            }

        private fun DataError.toRun(): DeviceRun =
            when (this) {
                is DataError.Network -> DeviceRun.Retry
                // The server rejected this request itself; sending it again changes nothing.
                is DataError.Validation, DataError.NotFound -> DeviceRun.GaveUp
            }
    }

/** Re-registers a pending token whenever the session becomes signed in (not on every token refresh). */
@Singleton
class SessionObserver
    @Inject
    constructor(
        private val session: SessionManager,
        private val registrar: DeviceRegistrar,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        private val started = AtomicBoolean(false)

        /** Idempotent. Call once from `Application.onCreate`. */
        fun start() {
            if (!started.compareAndSet(false, true)) return
            scope.launch {
                session.state
                    .map { it is SessionState.SignedIn }
                    .distinctUntilChanged()
                    .filter { it }
                    .collect { registrar.onSignedIn() }
            }
        }
    }
