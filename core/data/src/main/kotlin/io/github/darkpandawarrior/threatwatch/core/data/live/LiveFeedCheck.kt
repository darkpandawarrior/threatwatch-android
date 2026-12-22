package io.github.darkpandawarrior.threatwatch.core.data.live

import io.github.darkpandawarrior.threatwatch.core.domain.LiveCheck
import io.github.darkpandawarrior.threatwatch.core.domain.LiveState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * [LiveCheck] as one loop, alive while [active] is true, so two checks can never run at once.
 *
 *  - A check is due one interval after the last answer, wherever that answer came from, so coming back to the app
 *    asks at once only when the last one is old.
 *  - Failures double the wait, up to [MAX_WAIT]. Coming back to the app drops that wait, but never the server's
 *    `Retry-After`.
 *  - A 401 is left to the app's authenticator, which refreshes once for everybody. Nothing here signs out.
 */
internal class LiveFeedCheck(
    private val head: FeedHead,
    private val clock: Clock,
    scope: CoroutineScope,
    active: Flow<Boolean>,
) : LiveCheck {
    private val checking = MutableStateFlow(false)
    private val revision = MutableStateFlow(0)

    override val state: StateFlow<LiveState> =
        combine(head.answeredAt, checking, head.waiting, revision, ::LiveState).stateIn(scope, SharingStarted.Eagerly, LiveState())

    private var failures = 0

    /** Before this the server asked not to be asked. */
    private var notBefore = Instant.MIN

    init {
        scope.launch { active.distinctUntilChanged().collectLatest { if (it) run() } }
    }

    override suspend fun showNew() = head.show()

    private suspend fun run() {
        head.restore()
        // Set after a failure only; an answer sets the next time by itself.
        var retryAt: Instant? = null
        // With nothing saved, the screen is loading the first page itself.
        val firstDue = clock.instant().plus(LiveCheck.INTERVAL)
        while (true) {
            val answeredBefore = head.answeredAt.value
            // An answer "from the future" means the clock was set back; waiting for it could take hours.
            val last = answeredBefore?.takeUnless { it.isAfter(clock.instant()) }
            val due = maxOf(retryAt ?: last?.plus(LiveCheck.INTERVAL) ?: firstDue, notBefore)
            val wait = Duration.between(clock.instant(), due).toMillis()
            if (wait > 0) {
                delay(wait)
                // Something else answered while this slept: count from that instead.
                if (head.answeredAt.value != answeredBefore) {
                    retryAt = null
                    continue
                }
            }
            retryAt = check()
        }
    }

    /** One check. Returns when to try again after a failure, or null after an answer. */
    private suspend fun check(): Instant? {
        checking.value = true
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
            return when (result) {
                is HeadCheck.Answered -> {
                    failures = 0
                    if (result.foundMore) revision.update { it + 1 }
                    null
                }
                is HeadCheck.Failed -> {
                    failures = (failures + 1).coerceAtMost(MAX_DOUBLINGS)
                    result.retryAfter?.let { notBefore = clock.instant().plus(it) }
                    clock.instant().plus(minOf(LiveCheck.INTERVAL.multipliedBy(1L shl failures), MAX_WAIT))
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
