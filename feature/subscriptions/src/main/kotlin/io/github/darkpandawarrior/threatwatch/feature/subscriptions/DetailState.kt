package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Subscription

/** How the second of the detail's two independent loads (the matched stories) stands. */
sealed interface MatchesLoad {
    data object Loading : MatchesLoad

    data object Loaded : MatchesLoad

    data object Empty : MatchesLoad

    data class Failed(val error: DataError) : MatchesLoad
}

/** What the detail screen shows. See [reduceDetail] for the policy. */
sealed interface DetailState {
    data object Loading : DetailState

    /** The subscription failed: nothing to anchor the matches to, so the whole screen is an error with a retry. */
    data class Error(val error: DataError) : DetailState

    data class Content(
        val subscription: Subscription,
        val matches: MatchesLoad,
    ) : DetailState
}

/**
 * The partial-failure policy as a pure function, so a test needs no Compose and no ViewModel:
 *  - subscription still loading (`null`): [DetailState.Loading], whatever the matches say;
 *  - subscription failed: [DetailState.Error] (matches mean nothing without it), whatever the matches say;
 *  - subscription loaded: [DetailState.Content] with the matches section as it stands (loading, loaded, empty, or
 *    failed with its own inline retry).
 */
fun reduceDetail(
    subscription: Outcome<Subscription>?,
    matches: MatchesLoad,
): DetailState =
    when (subscription) {
        null -> DetailState.Loading
        is Outcome.Failure -> DetailState.Error(subscription.error)
        is Outcome.Success -> DetailState.Content(subscription.value, matches)
    }
