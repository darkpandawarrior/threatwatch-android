package io.github.darkpandawarrior.threatwatch.core.network.auth

import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import javax.inject.Inject

/**
 * OkHttp calls this on a 401. It asks [SessionManager] for a token newer than the one that failed and
 * retries the request with it, exactly once.
 *
 * `runBlocking` is acceptable here, and only here: `Authenticator.authenticate` is a blocking API that
 * OkHttp invokes on its own dispatcher thread (never the main thread), and blocking that thread while
 * the single-flight refresh runs is the contract. Calls awaiting the same refresh simply park.
 */
class TokenAuthenticator @Inject constructor(private val session: SessionManager) : Authenticator {
    override fun authenticate(route: Route?, response: Response): Request? {
        // The retry we already made also came back 401: stop, otherwise a revoked account loops forever.
        if (response.priorResponse != null) return null
        val failed = response.request.header("Authorization")?.removePrefix("Bearer ")
        val fresh = runBlocking { session.refreshAfter(failed) } ?: return null
        return response.request.withBearer(fresh)
    }
}
