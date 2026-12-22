package io.github.darkpandawarrior.threatwatch.feature.debug

import io.github.darkpandawarrior.threatwatch.core.domain.InsightRepository
import io.github.darkpandawarrior.threatwatch.core.domain.LiveCheck
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionDraft
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.model.CadenceKind
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.network.BackendControls
import io.github.darkpandawarrior.threatwatch.core.network.FailureMode
import io.github.darkpandawarrior.threatwatch.core.network.FailureScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalTime
import java.util.UUID
import javax.inject.Inject
import kotlin.random.Random

/** What one stress run did and whether it held. */
data class StressReport(
    val seed: Long,
    val steps: Int,
    /** Requests that came back as an error the app can show, which the faults are there to cause. */
    val errors: Int,
    /** Empty when it passed: nothing threw, nothing hung, and every switch ended as the server has it. */
    val problems: List<String>,
) {
    val passed: Boolean get() = problems.isEmpty()
}

/**
 * A seeded random walk over the app's real repositories on the fake server, with faults on: reads, pause taps,
 * creates, deletes, expired tokens and new stories, up to four at once. The seed fixes what is done and in which
 * order; how the replies interleave is real time. At the end the faults are lifted and every pause switch must
 * show what the server holds. It puts back what it changed, and does nothing on a backend that is not the fake.
 */
class StressRun
    @Inject
    constructor(
        private val backend: BackendControls,
        private val news: NewsRepository,
        private val subscriptions: SubscriptionRepository,
        private val insights: InsightRepository,
        private val controls: SubscriptionControls,
        private val live: LiveCheck,
    ) {
        suspend fun run(
            seed: Long,
            steps: Int = STEPS,
            onStep: (Int) -> Unit = {},
        ): StressReport {
            if (!backend.isFake) return StressReport(seed, 0, 0, listOf("only the fake server can be stressed"))
            val walk = Walk(Random(seed))
            val before = backend.config.value
            backend.update { it.copy(latencyMs = 0, failureMode = FailureMode.None) }
            try {
                walk.start()
                walk.steps(steps, onStep)
                walk.verify()
            } finally {
                withContext(NonCancellable) {
                    backend.update { it.copy(latencyMs = 0, failureMode = FailureMode.None) }
                    walk.putBack()
                    backend.update { before }
                }
            }
            return StressReport(seed, steps, walk.errors, walk.problems.toList())
        }

        /** One run's memory. Everything here is touched from the caller's dispatcher only. */
        private inner class Walk(
            private val random: Random,
        ) {
            val problems = mutableListOf<String>()
            var errors = 0
            private val pausedAtStart = mutableMapOf<String, Boolean>()
            private val known = mutableListOf<String>()
            private val created = mutableListOf<String>()
            private val stories = mutableListOf<String>()

            /** Starts the name of everything this run creates, and of nothing else. */
            private val mark = "Stress ${UUID.randomUUID().toString().take(8)}"

            private fun <T> took(outcome: Outcome<T>): T? {
                if (outcome is Outcome.Failure) errors++
                return outcome.getOrNull()
            }

            /** Runs [block]; a hang or an exception is a problem, an error answer is not. */
            private suspend fun step(
                what: String,
                block: suspend () -> Unit,
            ) {
                try {
                    if (withTimeoutOrNull(STEP_TIMEOUT_MS) { block() } == null) problems += "$what got no answer"
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    problems += "$what threw ${e.javaClass.simpleName}"
                }
            }

            suspend fun start() =
                step("reading the list") {
                    remember(took(insights.allSubscriptions()).orEmpty())
                    pausedAtStart.forEach { (id, _) -> known += id }
                    if (known.isEmpty()) problems += "the server has no subscription to work on"
                }

            private fun remember(list: List<Subscription>) = list.forEach { pausedAtStart.putIfAbsent(it.id, it.isPaused) }

            private suspend fun shown(id: String): Boolean? = controls.pauseStates.value[id]?.desired ?: subscriptions.observe(id).first()?.isPaused

            suspend fun steps(
                count: Int,
                onStep: (Int) -> Unit,
            ) = coroutineScope {
                val inFlight = Semaphore(AT_ONCE)
                repeat(count) { index ->
                    // Every choice is drawn here, in order, before anything runs, so a seed makes the same ones.
                    val kind = random.nextInt(100)
                    val pick = random.nextInt(Int.MAX_VALUE)
                    val pause = random.nextLong(0, 30)
                    inFlight.acquire()
                    launch {
                        try {
                            step("step ${index + 1}") { act(kind, pick) }
                        } finally {
                            inFlight.release()
                        }
                    }
                    delay(pause)
                    onStep(index + 1)
                }
            }

            private suspend fun act(
                kind: Int,
                pick: Int,
            ) {
                fun <T> List<T>.choose(): T? = if (isEmpty()) null else this[pick % size]
                when (kind) {
                    in 0..9 ->
                        backend.update {
                            it.copy(
                                failureMode = FAULTS[pick % FAULTS.size],
                                failureScope = if (pick % 7 == 0) FailureScope.Always else FailureScope.Once,
                                latencyMs = (pick % 40).toLong(),
                            )
                        }
                    in 10..14 -> backend.expireTokenNow()
                    in 15..19 -> {
                        backend.publishNow()
                        live.checkNow()
                    }
                    in 20..24 -> took(news.sections())
                    in 25..29 -> took(news.filterOptions(FilterField.entries[pick % FilterField.entries.size]))
                    in 30..39 -> stories.choose()?.let { took(news.story(it)) }
                    in 40..51 -> took(insights.allSubscriptions())?.let(::remember)
                    in 52..59 ->
                        backend.seededPush?.let { push ->
                            took(subscriptions.windowMatches(push.subscriptionId, push.windowId))
                                ?.let { window -> stories += window.stories.map { it.activityKey } }
                        }
                    in 60..84 -> known.choose()?.let { id -> shown(id)?.let { controls.setPaused(id, !it) } }
                    in 85..92 ->
                        if (created.size < MOST_CREATED) {
                            took(subscriptions.create(draft(pick)))?.let {
                                created += it.id
                                known += it.id
                            }
                        }
                    else ->
                        created.choose()?.let { id ->
                            if (took(controls.delete(id)) != null) {
                                created -= id
                                known -= id
                            }
                        }
                }
            }

            private fun draft(pick: Int) =
                SubscriptionDraft(
                    name = "$mark ${pick % 10_000}",
                    filters = SubscriptionFilters(mapOf(FilterField.Actors to listOf("LockBit"))),
                    cadenceKind = if (pick % 2 == 0) CadenceKind.Daily else CadenceKind.Realtime,
                    time = if (pick % 2 == 0) LocalTime.of(pick % 24, 0) else null,
                )

            private suspend fun settled(): Boolean =
                withTimeoutOrNull(SETTLE_TIMEOUT_MS) {
                    controls.pauseStates.first { states -> states.values.none { it.syncing } }
                } != null

            suspend fun verify() {
                backend.update { it.copy(latencyMs = 0, failureMode = FailureMode.None) }
                if (!settled()) problems += "a pause switch never settled"
                step("reading the server at the end") {
                    val server = took(insights.allSubscriptions())
                    if (server == null) {
                        problems += "the server could not be read with the faults off"
                        return@step
                    }
                    // The switches follow a fresh list a moment after it lands.
                    suspend fun wrong() = server.filter { shown(it.id) != it.isPaused }
                    var left = wrong()
                    var waited = 0
                    while (left.isNotEmpty() && waited++ < FOLLOW_TRIES) {
                        delay(FOLLOW_WAIT_MS)
                        left = wrong()
                    }
                    if (left.isNotEmpty()) problems += "${left.size} switches differ from the server, such as \"${left.first().name}\""
                    if (took(news.sections()) == null) problems += "the feed did not answer with the faults off"
                }
            }

            /** Deletes what this run created and sets the pause switches back to how it found them. */
            suspend fun putBack() {
                // A create whose answer was lost is on the server without this run knowing its id.
                val server = took(insights.allSubscriptions()).orEmpty()
                (created + server.filter { it.name.startsWith(mark) }.map { it.id }).distinct().forEach { step("deleting") { controls.delete(it) } }
                server.forEach { if (pausedAtStart[it.id] == !it.isPaused && !it.name.startsWith(mark)) controls.sendPaused(it.id, !it.isPaused) }
                settled()
            }
        }

        companion object {
            const val STEPS = 200
            private const val AT_ONCE = 4
            private const val MOST_CREATED = 5
            private const val STEP_TIMEOUT_MS = 30_000L
            private const val SETTLE_TIMEOUT_MS = 30_000L
            private const val FOLLOW_TRIES = 100
            private const val FOLLOW_WAIT_MS = 20L

            /** Timeout is left out: it holds a request for the full ten seconds. */
            private val FAULTS = listOf(FailureMode.None, FailureMode.None, FailureMode.ServerError, FailureMode.Offline, FailureMode.Unauthorized)
        }
    }
