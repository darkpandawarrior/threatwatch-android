package io.github.darkpandawarrior.threatwatch.core.data.live

import io.github.darkpandawarrior.threatwatch.core.domain.LiveCheck
import io.github.darkpandawarrior.threatwatch.core.domain.LiveState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * [LiveCheck] as one loop, alive while [active] is true, so two checks can never run at once.
 *
 *  - A check is due one interval after the last answer, wherever that answer came from, so coming back to the app
 *    asks at once only when the last one is old.
 *  - A check asked for (the debug console does) goes at once, or, during a `Retry-After`, as soon as that wait ends.
 *  - No check the app makes on its own starts within an interval of the one before, not even one that was cut off
 *    by leaving the app, so a network that drops and returns cannot turn into a request on every return.
 *  - Failures double the wait, up to [MAX_WAIT]. Coming back to the app, or back online, keeps that wait, so a
 *    network that comes and goes still backs off; it is dropped when the last answer is older than the wait. The
 *    server's `Retry-After` is never dropped.
 *  - A 401 is left to the app's authenticator, which refreshes once for everybody. Nothing here signs out.
 */
internal class LiveFeedCheck(
    private val head: FeedHead,
    private val clock: Clock,
    scope: CoroutineScope,
    active: Flow<Boolean>,
    signedOut: Flow<Boolean> = flowOf(false),
) : LiveCheck {
    private val checking = MutableStateFlow(false)
    private val revision = MutableStateFlow(0)

    override val state: StateFlow<LiveState> =
        combine(head.answeredAt, checking, head.waiting, revision, signedOut, ::LiveState).stateIn(scope, SharingStarted.Eagerly, LiveState())

    /** A [checkNow] not yet answered. One check covers every request made before it starts. */
    private val asked = Channel<Unit>(Channel.CONFLATED)

    /** A request held back by the server's wait. It outlives leaving the app. */
    private var owed = false

    private var failures = 0

    /** Set after a failure only; an answer sets the next time by itself. */
    private var retryAt: Instant? = null

    /** When the last request was made. */
    private var askedAt = Instant.EPOCH

    /** How long the wait that ends at [retryAt] is. */
    private var backoff = Duration.ZERO

    /** Before this the server asked not to be asked. */
    private var notBefore = Instant.EPOCH

    /** [notBefore], unless it is further off than any wait is let be: then the clock was set back since. */
    private fun serverWait(): Instant = notBefore.takeUnless { it.isAfter(clock.instant().plus(LONGEST_SERVER_WAIT)) } ?: Instant.EPOCH

    init {
        scope.launch { active.distinctUntilChanged().collectLatest { if (it) run() } }
    }

    override suspend fun showNew() = head.show()

    override fun checkNow() {
        asked.trySend(Unit)
    }

    private suspend fun run() {
        try {
            head.restore()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The saved copy could not be read. The checks go on; the first answer sets the time.
        }
        val now = clock.instant()
        // A wait further off than it was long means the clock was set back since.
        val outOfDate = head.answeredAt.value?.let { Duration.between(it, now) > backoff } == true
        if (outOfDate || retryAt?.let { Duration.between(now, it) > backoff } == true) retryAt = null
        // With nothing saved, the screen is loading the first page itself.
        val firstDue = now.plus(LiveCheck.INTERVAL)
        while (true) {
            val answeredBefore = head.answeredAt.value
            // An answer "from the future" means the clock was set back; waiting for it could take hours.
            val last = answeredBefore?.takeUnless { it.isAfter(clock.instant()) }
            // A request "from the future" also means the clock was set back.
            val spaced = askedAt.takeUnless { it.isAfter(clock.instant()) }?.plus(LiveCheck.INTERVAL) ?: Instant.EPOCH
            // The spacing and the backoff are for the app's own checks; a reader's waits for the server only.
            val due = if (owed) serverWait() else maxOf(retryAt ?: last?.plus(LiveCheck.INTERVAL) ?: firstDue, serverWait(), spaced)
            val wait = Duration.between(clock.instant(), due).toMillis()
            if (wait > 0) {
                val wanted = withTimeoutOrNull(wait) { asked.receive() } != null
                // Asked for, it goes now, backoff or not. The server's Retry-After still holds.
                if (wanted && clock.instant().isBefore(serverWait())) {
                    owed = true
                    continue
                }
                // Something else answered while this slept: count from that instead.
                if (!wanted && head.answeredAt.value != answeredBefore) {
                    retryAt = null
                    owed = false
                    continue
                }
            }
            asked.tryReceive()
            check()
        }
    }

    /** One check, and when to try again if it fails. */
    private suspend fun check() {
        checking.value = true
        owed = false
        askedAt = clock.instant()
        try {
            val result =
                try {
                    head.check()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // The saved copy could not be read or written. Try again later, like any failure.
                    HeadCheck.Failed(retryAfter = null)
                }
            when (result) {
                is HeadCheck.Answered -> {
                    failures = 0
                    retryAt = null
                    if (result.foundMore) revision.update { it + 1 }
                }
                is HeadCheck.Failed -> {
                    failures = (failures + 1).coerceAtMost(MAX_DOUBLINGS)
                    result.retryAfter?.let { notBefore = clock.instant().plus(it) }
                    backoff = minOf(LiveCheck.INTERVAL.multipliedBy(1L shl failures), MAX_WAIT)
                    retryAt = clock.instant().plus(backoff)
                }
            }
        } finally {
            checking.value = false
        }
    }

    private companion object {
        val MAX_WAIT: Duration = Duration.ofMinutes(10)
        const val MAX_DOUBLINGS = 10
    }
}
