package io.github.darkpandawarrior.threatwatch.core.data.device

import io.github.darkpandawarrior.threatwatch.core.data.ErrorReporter
import io.github.darkpandawarrior.threatwatch.core.data.RegistrationGivenUpException
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.network.auth.ApplicationScope
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionState
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkError
import io.github.darkpandawarrior.threatwatch.core.security.CrashReportKeys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.distinctUntilChanged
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
    /**
     * One registration at a time. [replace] drops a run that has not finished, for a newer token or a new sign-in.
     * Without it a waiting run stays, with its attempts and backoff, so that it can reach its last one and give up.
     */
    fun enqueueRegister(replace: Boolean)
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
            scheduler.enqueueRegister(replace = true)
        }

        /**
         * [afterSignOut] when the session was seen signed out first: a waiting run is from before, and may be about
         * to finish as signed out. A process that starts signed in is not a new sign-in.
         */
        suspend fun onSignedIn(afterSignOut: Boolean = false) {
            if (store.snapshot().isPending) scheduler.enqueueRegister(replace = afterSignOut)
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
        private val reporter: ErrorReporter,
    ) {
        /** [attempt] counts from 0, as WorkManager does: the last one that fails is reported. */
        suspend fun register(attempt: Int = 0): DeviceRun = registrations.mutex.withLock { registerNow(attempt) }

        private suspend fun registerNow(attempt: Int): DeviceRun {
            // Signed out: finish without a request; SessionObserver re-enqueues on sign-in.
            if (session.state.value !is SessionState.SignedIn) return DeviceRun.SkippedSignedOut
            val state = store.snapshot()
            val token = state.latestToken
            if (token == null || !state.isPending) return DeviceRun.Done
            var failed: NetworkError? = null
            return when (val result = devices.register(token) { failed = it }) {
                is Outcome.Success -> {
                    // The server has it: record that even if this run is being cancelled by a newer token. If sign-out
                    // has stopped waiting for this request, it is queued for the lock to revoke the id stored here.
                    withContext(NonCancellable) { store.markRegistered(token, result.value.id) }
                    DeviceRun.Done
                }
                is Outcome.Failure -> {
                    val run = result.error.toRun()
                    val lastTry = run == DeviceRun.GaveUp || (run == DeviceRun.Retry && attempt + 1 >= MAX_ATTEMPTS)
                    if (lastTry) failed?.let(::reportGivenUp)
                    run
                }
            }
        }

        /** Without this a phone that will get no pushes leaves no trace. Kind and status only. */
        private fun reportGivenUp(error: NetworkError) {
            // Spelled out: R8 renames the classes, and mapping files do not cover custom key values.
            val (kind, status) =
                when (error) {
                    NetworkError.Unauthorized -> "Unauthorized" to 401
                    NetworkError.Timeout -> "Timeout" to null
                    NetworkError.NoConnection -> "NoConnection" to null
                    is NetworkError.Server -> "Server" to error.code
                    is NetworkError.Client -> "Client" to error.code
                    is NetworkError.Serialization -> "Serialization" to null
                    is NetworkError.Unknown -> "Unknown" to null
                }
            val keys = mutableMapOf(CrashReportKeys.ENDPOINT to REGISTER_ENDPOINT, CrashReportKeys.ERROR to kind)
            status?.let { keys[CrashReportKeys.LAST_HTTP_STATUS] = it.toString() }
            reporter.recordNonFatal(RegistrationGivenUpException(kind, status), keys)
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

/** Registers a pending token whenever the session is found, or becomes, signed in (not on every token refresh). */
@Singleton
class SessionObserver
    @Inject
    constructor(
        private val session: SessionManager,
        private val registrar: DeviceRegistrar,
        private val news: NewsRepository,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        private val started = AtomicBoolean(false)

        /** Idempotent. Call once from `Application.onCreate`. */
        fun start() {
            if (!started.compareAndSet(false, true)) return
            scope.launch {
                var signedOutSeen = false
                session.state
                    .map { it is SessionState.SignedIn }
                    .distinctUntilChanged()
                    .collect { signedIn ->
                        if (signedIn) {
                            registrar.onSignedIn(afterSignOut = signedOutSeen)
                        } else {
                            signedOutSeen = true
                            // Sign-out has done this already, unless the process died first.
                            news.clearCache()
                        }
                    }
            }
        }
    }
