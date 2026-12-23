package io.github.darkpandawarrior.threatwatch.core.domain.ask

import java.time.Instant
import javax.inject.Qualifier

/**
 * The [AskEngine] the screens use. The app hands them the on-device engine when the build has one bound, and a
 * plain counting stand-in when it does not.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ScreenAsk

/** When the reader last left the Now screen, so it can say what changed since. */
interface VisitLog {
    suspend fun lastVisit(): Instant?

    suspend fun visited(at: Instant)
}
