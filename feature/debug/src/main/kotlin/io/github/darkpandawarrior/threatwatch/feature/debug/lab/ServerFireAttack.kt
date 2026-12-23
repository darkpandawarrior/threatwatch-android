package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import androidx.paging.PagingDataEvent
import androidx.paging.PagingDataPresenter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.network.BackendControls
import io.github.darkpandawarrior.threatwatch.core.network.FailureMode
import io.github.darkpandawarrior.threatwatch.core.network.FailureScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * Holds the feed list the way the feed screen does, then makes every request fail for [fire]: server errors,
 * stalls and dropped connections in turn, while the list is pulled to refresh and stories are read. Counts what the
 * list still holds, what was thrown, and how long the first good answer takes once the faults are off.
 */
class ServerFireAttack internal constructor(
    private val news: NewsRepository,
    private val backend: BackendControls,
    private val fire: Duration,
    private val step: Duration,
) : Attack {
    @Inject
    constructor(news: NewsRepository, backend: BackendControls) : this(news, backend, 10.seconds, 1.seconds)

    override val order = 5
    override val info =
        AttackInfo(
            id = "server-fire",
            title = "Set the server on fire while they read",
            does = "For ${fire.inWholeSeconds} seconds every request gets a 500, a stall or a dropped connection.",
            why =
                "The list is read from the saved copy, and a refresh that fails writes nothing to it. " +
                    "Failures come back as values the screen can show, not as exceptions.",
            defence = "FeedRemoteMediator",
            test = "FeedRemoteMediatorTest, NewsRepositoryCacheTest",
        )

    override fun run(seed: Long) =
        channelFlow {
            val random = Random(seed)
            val list =
                object : PagingDataPresenter<StoryCard>() {
                    override suspend fun presentPagingDataEvent(event: PagingDataEvent<StoryCard>) = Unit
                }
            var crashes = 0
            var failed = 0
            val reading =
                launch {
                    try {
                        news.feed(FeedQuery()).collectLatest { list.collectFrom(it) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        crashes++
                    }
                }
            try {
                val first =
                    withTimeoutOrNull(FIRST_PAGE) {
                        while (list.size == 0) delay(POLL)
                        list.size
                    }
                if (first == null) {
                    send(notTested("The list was empty before the fire, so there was nothing to lose."))
                    return@channelFlow
                }
                val before: Int = first
                var fewest: Int = before
                val key = list.snapshot().items.first().activityKey

                /** One thing the reader does. It lands when it throws or costs the reader a story. */
                suspend fun read(action: suspend () -> Outcome<*>?) {
                    var threw = false
                    try {
                        // Only what the faults do counts: a story that is not there fails with or without a fire.
                        if ((action() as? Outcome.Failure)?.error is DataError.Network) failed++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        threw = true
                        crashes++
                    }
                    fewest = minOf(fewest, list.size)
                    send(AttackEvent.Shot(landed = threw || list.size < before))
                }

                val faults = listOf(FailureMode.ServerError, FailureMode.Offline, FailureMode.Timeout).shuffled(random)
                val reads = mutableListOf<Job>()
                repeat((fire / step).toInt()) { turn ->
                    val fault = faults[turn % faults.size]
                    backend.update { it.copy(failureMode = fault, failureScope = FailureScope.Always) }
                    reads += launch { read { news.sections() } }
                    reads += launch { read { news.story(key) } }
                    reads +=
                        launch {
                            read {
                                list.refresh()
                                delay(step / 2)
                                null
                            }
                        }
                    delay(step)
                    fewest = minOf(fewest, list.size)
                }

                backend.update { it.quiet() }
                val lifted = TimeSource.Monotonic.markNow()
                val back =
                    withTimeoutOrNull(RECOVERY) {
                        while (news.sections() !is Outcome.Success) delay(POLL)
                        lifted.elapsedNow()
                    }
                // Stalled requests are still waiting out their timeout. Give them a moment, then let them go.
                withTimeoutOrNull(STRAGGLERS) { reads.forEach { it.join() } }
                reads.forEach { it.cancel() }
                fewest = minOf(fewest, list.size)

                val judged =
                    verdict(
                        crashes == 0 && fewest >= before && back != null,
                        Fact("$fewest of $before", "stories still listed"),
                        Fact("$crashes", "exceptions thrown"),
                        Fact(back?.let { "${it.inWholeMilliseconds} ms" } ?: "never", "until it answered again"),
                        note = "$failed reads failed during the fire and came back as errors the screen can show.",
                    )
                val bad = judged.verdict.outcome == AttackOutcome.GotThrough
                send(
                    if (!bad && failed == 0) {
                        notTested("No read failed, so the fire never reached the app.", *judged.verdict.facts.toTypedArray())
                    } else {
                        judged
                    },
                )
            } finally {
                backend.update { it.quiet() }
                reading.cancel()
            }
        }

    private companion object {
        val FIRST_PAGE = 10.seconds
        val RECOVERY = 30.seconds
        val STRAGGLERS = 2.seconds
        val POLL = 50.milliseconds
    }

    @Module
    @InstallIn(SingletonComponent::class)
    interface Bind {
        @Binds
        @IntoSet
        fun attack(attack: ServerFireAttack): Attack
    }
}
