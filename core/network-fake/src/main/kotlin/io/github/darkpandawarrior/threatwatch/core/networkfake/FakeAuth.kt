package io.github.darkpandawarrior.threatwatch.core.networkfake

import io.github.darkpandawarrior.threatwatch.core.network.auth.AccessToken
import java.time.Clock
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * The fake's token authority. A request is authorised only when it carries a token this object issued
 * that has neither expired nor been revoked; anything else is a 401 like the real service would send.
 */
internal class FakeAuth(private val clock: Clock) {
    private val tokens = ConcurrentHashMap<String, Instant>()
    private val issuedCount = AtomicInteger()
    private val refusedCount = AtomicInteger()

    val issued: Int get() = issuedCount.get()

    /** Requests answered 401, counted by the dispatcher through [refused]. */
    val refusals: Int get() = refusedCount.get()

    fun refused() {
        refusedCount.incrementAndGet()
    }

    fun issue(ttlSeconds: Int): AccessToken {
        val value = "fake-" + UUID.randomUUID().toString().replace("-", "")
        val expiresAt = clock.instant().plusSeconds(ttlSeconds.toLong())
        tokens[value] = expiresAt
        issuedCount.incrementAndGet()
        return AccessToken(value, expiresAt)
    }

    fun isValid(authorizationHeader: String?): Boolean {
        val value = authorizationHeader?.removePrefix("Bearer ")?.takeIf { authorizationHeader.startsWith("Bearer ") } ?: return false
        val expiresAt = tokens[value] ?: return false
        return clock.instant().isBefore(expiresAt)
    }

    /** Revoke every token that is still good, so the next request with any of them gets a real 401. */
    fun revokeAll() {
        tokens.clear()
    }
}
