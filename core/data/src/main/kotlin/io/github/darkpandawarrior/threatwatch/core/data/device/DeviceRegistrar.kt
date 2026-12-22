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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/** Hands work to the OS scheduler. An interface so the registrar can be tested without WorkManager. */
interface DeviceWorkScheduler {
    /** Unique, REPLACE: a newer token supersedes a run that has not finished. */
    fun enqueueRegister()
}

/**
 * Entry points for the app: FCM's `onNewToken` calls [onNewToken]; [SessionObserver] calls [onSignedIn].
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
    }

/** Held by a registration while it is in flight and by sign-out, so neither runs in the middle of the other. */
@Singleton
class RegistrationLock
    @Inject
    constructor() {
        val mutex = Mutex()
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
        private val registrations: RegistrationLock,
    ) {
        suspend fun register(): DeviceRun = registrations.mutex.withLock { registerNow() }

        private suspend fun registerNow(): DeviceRun {
            // Signed out: finish without a request; SessionObserver re-enqueues on sign-in.
            if (session.state.value !is SessionState.SignedIn) return DeviceRun.SkippedSignedOut
            val state = store.snapshot()
            val token = state.latestToken
            if (token == null || !state.isPending) return DeviceRun.Done
            return when (val result = devices.register(token)) {
                is Outcome.Success -> {
                    // The server has it: record that even if this run is being cancelled by a newer token. If sign-out
                    // has stopped waiting for this request, it is queued for the lock to revoke the id stored here.
                    withContext(NonCancellable) { store.markRegistered(token, result.value.id) }
                    DeviceRun.Done
                }
                is Outcome.Failure -> result.error.toRun()
            }
        }

        private fun DataError.toRun(): DeviceRun =
            when (this) {
                // Unauthorized too: while signed in, a 401 that gets this far means the token refresh failed or the new
                // token was refused, and a later run can get past either. MAX_ATTEMPTS bounds the retries.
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
