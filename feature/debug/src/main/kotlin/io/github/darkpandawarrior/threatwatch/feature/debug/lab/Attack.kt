package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import kotlinx.coroutines.flow.Flow

/**
 * One attack the lab can run against the server inside the app. Each is one class in one file, which also binds it
 * into the set [AttackLab] takes, so adding one edits nothing else.
 *
 * The rule: a verdict is measured in the run that reports it, on the code that ships. An attack can win.
 */
interface Attack {
    /** Where it is listed. */
    val order: Int
    val info: AttackInfo

    /**
     * Runs the attack. Emits an [AttackEvent.Shot] for each request, push, tap or input and ends with one
     * [AttackEvent.Judged]. Whatever it changed it puts back, also when it is cancelled or fails. [seed] fixes the
     * random choices.
     */
    fun run(seed: Long): Flow<AttackEvent>
}

/**
 * An attack's words. They live with the attack and not in resources, so that one file holds all of it: they are
 * evidence, like the request log, and the app is English only.
 */
data class AttackInfo(
    val id: String,
    /** In the attacker's words. */
    val title: String,
    /** What the run does. */
    val does: String,
    /** Why the defence should hold, in two sentences. */
    val why: String,
    /** The class that does the defending. */
    val defence: String,
    /** The test that holds it outside the app. */
    val test: String,
)

sealed interface AttackEvent {
    /** One thing thrown at the app. [landed] is null while only the end of the run can say what came of it. */
    data class Shot(val landed: Boolean?) : AttackEvent

    data class Judged(val verdict: Verdict) : AttackEvent
}

enum class AttackOutcome { Held, GotThrough, NotTested }

/** One measured number and what it counts. */
data class Fact(
    val value: String,
    val label: String,
)

data class Verdict(
    val outcome: AttackOutcome,
    val facts: List<Fact> = emptyList(),
    val note: String? = null,
    /** What got through is a choice the app documents, and the note gives the reason. */
    val byChoice: Boolean = false,
)

/** Held when [held]; the measurement is the same either way. */
fun verdict(
    held: Boolean,
    vararg facts: Fact,
    note: String? = null,
) = AttackEvent.Judged(Verdict(if (held) AttackOutcome.Held else AttackOutcome.GotThrough, facts.toList(), note))

/** The run could not measure what it is about, and says so: that is neither a win nor a loss. */
fun notTested(
    reason: String,
    vararg facts: Fact,
) = AttackEvent.Judged(Verdict(AttackOutcome.NotTested, facts.toList(), reason))
