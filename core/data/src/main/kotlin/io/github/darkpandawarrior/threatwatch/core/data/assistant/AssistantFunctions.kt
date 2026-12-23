package io.github.darkpandawarrior.threatwatch.core.data.assistant

import io.github.darkpandawarrior.threatwatch.core.data.settings.AppSettings
import io.github.darkpandawarrior.threatwatch.core.domain.InsightRepository
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionFlagStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Clock
import java.time.Duration
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

/** Why an assistant was not answered. [message] is all it is told. */
class AssistantRefused(
    val reason: Reason,
) : Exception(reason.message) {
    enum class Reason(val message: String) {
        SwitchedOff("Assistant access is off in ThreatWatch settings."),
        SignedOut("Nobody is signed in to ThreatWatch."),
        Locked("ThreatWatch has its app lock on. Open the app instead."),
        NoSuchWatch("No single watch has exactly that name."),
        Unavailable("ThreatWatch could not reach its server."),
    }
}

private val LOOK_BACK = Duration.ofDays(30)
private const val TITLES = 5
private const val MOST_READ = 20
private val SETTLE_WITHIN = 10.seconds

/**
 * What the phone's assistant may ask for. Whoever it is, what it is told leaves the app, so only CLEAR and GREEN
 * stories are named, and nothing is answered while the switch is off, after sign-out or with the app lock on.
 */
class AssistantFunctions
    @Inject
    constructor(
        private val settings: AppSettings,
        private val session: SessionFlagStore,
        private val insights: InsightRepository,
        private val news: NewsRepository,
        private val controls: SubscriptionControls,
        private val clock: Clock,
    ) {
        suspend fun nextAlert(watchName: String): String {
            val watch = watch(watchName)
            val at = watch.nextFireAt
            return allowed(
                when {
                    watch.isPaused -> "${watch.name} is paused, so no alert is due."
                    at == null -> "${watch.name} has no scheduled time for its next alert."
                    else -> "The next alert for ${watch.name} is due at $at."
                },
            )
        }

        suspend fun latestTitles(watchName: String): List<String> {
            val watch = watch(watchName)
            val now = clock.instant()
            val sample = loaded(insights.cardsIn(watch.filters, now.minus(LOOK_BACK), now))
            val titles = mutableListOf<String>()
            // The list carries no marking, so each story is opened to read its own.
            for (card in sample.cards.sortedByDescending { it.publishedAt }.take(MOST_READ)) {
                val story = (news.story(card.activityKey) as? Outcome.Success)?.value ?: continue
                if (story.tlp == Tlp.Clear || story.tlp == Tlp.Green) titles += story.title
                if (titles.size == TITLES) break
            }
            return allowed(titles)
        }

        suspend fun setPaused(
            watchName: String,
            paused: Boolean,
        ): String {
            val watch = watch(watchName)
            val done = if (paused) "paused" else "resumed"
            // Through the same path as the switch on screen, so the two cannot pass each other.
            controls.sendPaused(watch.id, paused)
            val states = withTimeoutOrNull(SETTLE_WITHIN) { controls.pauseStates.first { it[watch.id]?.syncing != true } }
            return when {
                states == null -> "Asked for ${watch.name} to be $done. The server has not confirmed it yet."
                states[watch.id]?.lastError != null -> "${watch.name} could not be $done."
                // A tap in the app while this was in flight wins, so say what the server holds.
                states[watch.id]?.let { it.confirmed != paused } == true ->
                    "${watch.name} is not $done. It was changed again while this was being sent."
                else -> "${watch.name} is $done."
            }
        }

        private suspend fun watch(name: String): Subscription {
            gate()
            val found = loaded(insights.allSubscriptions()).singleOrNull { it.name == name }
            gate()
            return found ?: throw AssistantRefused(AssistantRefused.Reason.NoSuchWatch)
        }

        /** Asked again before anything is handed over: a sign-out may have landed while it was being read. */
        private suspend fun <T> allowed(answer: T): T {
            gate()
            return answer
        }

        private suspend fun gate() {
            val prefs = settings.prefs.first()
            val reason =
                when {
                    !prefs.assistantAccess -> AssistantRefused.Reason.SwitchedOff
                    session.signedOut.first() -> AssistantRefused.Reason.SignedOut
                    prefs.appLock -> AssistantRefused.Reason.Locked
                    else -> return
                }
            throw AssistantRefused(reason)
        }

        private fun <T> loaded(outcome: Outcome<T>): T =
            (outcome as? Outcome.Success)?.value ?: throw AssistantRefused(AssistantRefused.Reason.Unavailable)
    }
