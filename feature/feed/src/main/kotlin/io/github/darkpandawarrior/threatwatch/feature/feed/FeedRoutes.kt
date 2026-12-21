package io.github.darkpandawarrior.threatwatch.feature.feed

import kotlinx.serialization.Serializable

/** The feed (a top-level destination). Opening a story is the host's job: see `onOpenStory` on [FeedDestination]. */
@Serializable
data object FeedRoute
