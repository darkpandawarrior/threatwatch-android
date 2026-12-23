package io.github.darkpandawarrior.threatwatch.core.domain

import kotlinx.coroutines.flow.StateFlow
import java.time.Duration
import java.time.Instant

/** What the live check knows right now. */
data class LiveState(
    /** When the server last answered for the head of the plain feed; null before it ever has. */
    val lastSuccessAt: Instant? = null,
    /** True while a check is running. */
    val checking: Boolean = false,
    /** Stories the server has that the saved feed does not show yet: new since the reader last saw the list. */
    val newKeys: Set<String> = emptySet(),
    /** Goes up once for each check that finds a story no earlier check had found. */
    val revision: Int = 0,
    /** True once the reader signed out. Nothing is checked then, so no answer is on its way. */
    val signedOut: Boolean = false,
) {
    /** True while the last success is under two intervals old. */
    fun isLive(now: Instant): Boolean =
        lastSuccessAt != null && Duration.between(lastSuccessAt, now) < LiveCheck.INTERVAL.multipliedBy(2)
}

/**
 * The one timer behind everything that claims to be live: it asks for the head of the feed every [INTERVAL]
 * while the app is on screen and online.
 */
interface LiveCheck {
    val state: StateFlow<LiveState>

    /** Puts [LiveState.newKeys] at the head of the saved feed. For when the reader is at the top. */
    suspend fun showNew()

    /**
     * Checks now instead of at the next interval, or as soon as the app is on screen and online. For the debug
     * console, which has just made the server publish.
     */
    fun checkNow() = Unit

    companion object {
        val INTERVAL: Duration = Duration.ofSeconds(60)
    }
}
