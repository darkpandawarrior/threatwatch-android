package io.github.darkpandawarrior.threatwatch.core.network.auth

import java.time.Instant

/** A bearer token and when the issuer says it stops working. [value] is a secret: never log it. */
data class AccessToken(val value: String, val expiresAt: Instant? = null) {
    override fun toString(): String = "AccessToken(expiresAt=$expiresAt)"
}

/**
 * Where tokens come from. The app has no sign-in screen and takes the reader to be signed in already, so how a
 * token is obtained sits behind this interface and can change without touching the HTTP stack.
 * A real build would implement this with a refresh-token exchange against the identity provider; the fake
 * backend and the live dev source implement it without one.
 */
interface TokenSource {
    /** Obtain a fresh access token. May take a while (the fake takes ~1 s) and may throw. */
    suspend fun refresh(): AccessToken
}
