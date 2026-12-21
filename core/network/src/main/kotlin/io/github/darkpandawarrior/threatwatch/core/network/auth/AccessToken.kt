package io.github.darkpandawarrior.threatwatch.core.network.auth

import java.time.Instant

/** A bearer token and when the issuer says it stops working. [value] is a secret: never log it. */
data class AccessToken(val value: String, val expiresAt: Instant? = null) {
    override fun toString(): String = "AccessToken(expiresAt=$expiresAt)"
}

/**
 * Where tokens come from. The task says "assume the user is already signed in and the app gets an
 * access token from a component you design": this is that seam. A real build would implement it with
 * a refresh-token exchange against the identity provider; the fake and the live dev source below
 * implement it without one.
 */
interface TokenSource {
    /** Obtain a fresh access token. May take a while (the fake takes ~1 s) and may throw. */
    suspend fun refresh(): AccessToken
}
