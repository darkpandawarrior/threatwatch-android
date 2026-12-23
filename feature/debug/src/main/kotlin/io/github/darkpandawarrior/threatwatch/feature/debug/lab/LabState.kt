package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import java.time.Instant

/** One attack and what its latest run has shown. */
data class CardState(
    val info: AttackInfo,
    val running: Boolean = false,
    val bounced: Int = 0,
    val landed: Int = 0,
    /** Shots whose result only the end of the run can tell. */
    val waiting: Int = 0,
    val verdict: Verdict? = null,
    /** The seed of the latest run, when it started and how long it took: what a report needs to say. */
    val seed: Long? = null,
    val startedAt: Instant? = null,
    val tookMs: Long? = null,
) {
    val shots: Int get() = bounced + landed + waiting

    fun on(event: AttackEvent): CardState =
        when (event) {
            is AttackEvent.Shot ->
                when (event.landed) {
                    true -> copy(landed = landed + 1)
                    false -> copy(bounced = bounced + 1)
                    null -> copy(waiting = waiting + 1)
                }
            is AttackEvent.Judged ->
                when (event.verdict.outcome) {
                    AttackOutcome.Held -> copy(verdict = event.verdict, bounced = bounced + waiting, waiting = 0)
                    AttackOutcome.GotThrough -> copy(verdict = event.verdict, landed = landed + waiting, waiting = 0)
                    AttackOutcome.NotTested -> copy(verdict = event.verdict, waiting = 0)
                }
        }
}

data class LabState(
    val cards: List<CardState> = emptyList(),
) {
    val running: Boolean get() = cards.any { it.running }
    val bounced: Int get() = cards.sumOf { it.bounced }
    val landed: Int get() = cards.sumOf { it.landed }
    val waiting: Int get() = cards.sumOf { it.waiting }

    fun count(outcome: AttackOutcome): Int = cards.count { it.verdict?.outcome == outcome }
}
