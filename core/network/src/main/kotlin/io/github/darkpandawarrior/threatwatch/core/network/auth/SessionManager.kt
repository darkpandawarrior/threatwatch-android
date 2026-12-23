package io.github.darkpandawarrior.threatwatch.core.network.auth

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SessionState {
    data object SignedOut : SessionState

    /** [token] is null until the first refresh: the premise is "already signed in", not "already holding a token". */
    data class SignedIn(val token: AccessToken?) : SessionState
}

/**
 * Owns the access token and makes refreshing it safe under concurrency.
 *
 * The token lives in memory only. The signed-in flag is persisted (DataStore `session.preferences_pb`)
 * so a signed-out user stays signed out after process death. A production build would keep a refresh
 * token in encrypted storage (Keystore-backed) and re-derive access tokens from it; the access token
 * itself is short-lived and cheap to re-obtain, so it is not worth persisting.
 */
@Singleton
class SessionManager @Inject constructor(
    private val tokenSource: TokenSource,
    private val flagStore: SessionFlagStore,
    @ApplicationScope scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<SessionState>(SessionState.SignedIn(null))
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val _refreshing = MutableStateFlow(false)

    /** True only while a token refresh is actually in flight (the UI shows a shield after a short debounce). */
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    /** Serialises refreshes: this is the single-flight guard. */
    private val refreshLock = Mutex()

    /** Refreshes that have succeeded and failed so far. A waiter that sees one move while queued takes that answer. */
    @Volatile
    private var refreshes = 0

    @Volatile
    private var failedRefreshes = 0

    /** Completes once the persisted flag has been applied, so no request races a restored sign-out. */
    private val restored: Job =
        scope.launch {
            if (flagStore.signedOut.first()) _state.update { SessionState.SignedOut }
        }

    /** The bearer value to send right now, or null when signed out or no token has been issued yet. */
    fun currentToken(): String? = (_state.value as? SessionState.SignedIn)?.token?.value

    suspend fun signIn(token: AccessToken? = null) {
        restored.join()
        refreshLock.withLock { _state.value = SessionState.SignedIn(token) }
        flagStore.setSignedOut(false)
    }

    suspend fun signOut() {
        restored.join()
        refreshLock.withLock { _state.value = SessionState.SignedOut }
        flagStore.setSignedOut(true)
    }

    /**
     * Called by the authenticator after a request carrying [failed] (the bearer value it sent, or null
     * if it sent none) came back 401. Returns the token to retry with, or null to give up.
     *
     * Single-flight: one refresh runs while every other caller waits on the lock. A caller queued behind it takes
     * its answer: the token, even one that reads the same as [failed] (the live flavor's source returns a fixed
     * one), or the failure. A caller whose [failed] is no longer the current token gets the current one with no
     * refresh at all, so 401s for a replaced token cost nothing more.
     *
     * A 401 that arrives after a refresh has ended, carrying the current token, starts another. With a fixed token
     * that means only the queued callers share: OkHttp holds back async calls to a host beyond five, and each later
     * group can refresh again.
     */
    suspend fun refreshAfter(failed: String?): String? {
        restored.join()
        val refreshesOnArrival = refreshes
        val failuresOnArrival = failedRefreshes
        return refreshLock.withLock {
            val signedIn = _state.value as? SessionState.SignedIn ?: return@withLock null
            val current = signedIn.token
            if (current != null && (current.value != failed || refreshes != refreshesOnArrival)) return@withLock current.value
            if (failedRefreshes != failuresOnArrival) return@withLock null
            _refreshing.value = true
            try {
                val fresh = tokenSource.refresh()
                _state.value = SessionState.SignedIn(fresh)
                refreshes++
                fresh.value
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Refresh failed: report "no token" and let the original 401 stand. The stale token is
                // kept, so the next 401 attempts a refresh again instead of wedging.
                failedRefreshes++
                null
            } finally {
                _refreshing.value = false
            }
        }
    }
}
