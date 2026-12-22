package io.github.darkpandawarrior.threatwatch.feature.story

import io.github.darkpandawarrior.threatwatch.core.domain.insight.MatchResult

/** What a story opened from a subscription says about that subscription. */
sealed interface WhyMatched {
    /** [result] is this story against the filters the subscription has now. */
    data class Checked(
        val subscriptionId: String,
        val name: String,
        val paused: Boolean,
        val result: MatchResult,
    ) : WhyMatched

    /** The subscription was deleted. */
    data object Unavailable : WhyMatched
}
