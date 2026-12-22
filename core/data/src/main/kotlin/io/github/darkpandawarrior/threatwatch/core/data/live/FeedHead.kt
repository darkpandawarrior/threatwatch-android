package io.github.darkpandawarrior.threatwatch.core.data.live

import kotlinx.coroutines.flow.StateFlow
import java.time.Duration
import java.time.Instant

/** The longest a `Retry-After` is obeyed, so that one odd header cannot stop the checks for the day. */
internal val LONGEST_SERVER_WAIT: Duration = Duration.ofHours(1)

/** What one look at the head of the feed came to. */
sealed interface HeadCheck {
    /** [foundMore] is true when a story turned up that no earlier look had found. */
    data class Answered(val foundMore: Boolean) : HeadCheck

    /** [retryAfter] is the server's `Retry-After`, when it sent one. */
    data class Failed(val retryAfter: Duration?) : HeadCheck
}

/** The head of the saved feed, as the live check sees it. */
interface FeedHead {
    /** When the server last answered for the head of the feed; null when it never has. */
    val answeredAt: StateFlow<Instant?>

    /** Keys the server has that the saved feed does not show yet. */
    val waiting: StateFlow<Set<String>>

    /** Takes [answeredAt] from the saved copy when nothing has answered in this process. */
    suspend fun restore()

    suspend fun check(): HeadCheck

    /** Saves the waiting stories at the head of the feed. */
    suspend fun show()
}
