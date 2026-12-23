package io.github.darkpandawarrior.threatwatch.core.domain.ask

import java.time.Instant

/** When the reader last left the Now screen, so it can say what changed since. */
interface VisitLog {
    suspend fun lastVisit(): Instant?

    suspend fun visited(at: Instant)

    /** At sign-out: the next account has not looked yet. */
    suspend fun forget()
}
