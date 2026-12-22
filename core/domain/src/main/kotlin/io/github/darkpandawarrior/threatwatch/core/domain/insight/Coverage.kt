package io.github.darkpandawarrior.threatwatch.core.domain.insight

import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.model.Subscription

/** Whether anything watches a set of stories. Only the first two are worth telling the user. */
sealed interface Coverage {
    /** No story fits any subscription. */
    data object Uncovered : Coverage

    /** No story fits an active subscription, and some fit the paused ones in [by]. */
    data class PausedOnly(val by: List<Subscription>) : Coverage

    /** Something is watching, or it cannot be told. */
    data object Silent : Coverage
}

/** A subscription whose categories cannot be checked keeps this silent: it may be the one that watches. */
fun coverage(
    stories: List<Story>,
    subscriptions: List<Subscription>,
    sectionLabels: Map<String, String>?,
): Coverage {
    val paused = mutableListOf<Subscription>()
    for (subscription in subscriptions) {
        val results = stories.map { matchStory(it, subscription.filters, sectionLabels) }
        if (results.any { it is MatchResult.Unknown }) return Coverage.Silent
        if (results.any { it is MatchResult.Fits }) {
            if (!subscription.isPaused) return Coverage.Silent
            paused += subscription
        }
    }
    return if (paused.isEmpty()) Coverage.Uncovered else Coverage.PausedOnly(paused)
}

/**
 * [coverage] of one row. [subscriptions] is null when the whole list could not be read. A CVE row is silent
 * because no subscription can filter on one.
 */
fun Standout.coverage(
    subscriptions: List<Subscription>?,
    sectionLabels: Map<String, String>?,
): Coverage =
    if (field == EntityField.Cve || subscriptions == null) Coverage.Silent else coverage(stories, subscriptions, sectionLabels)
