package io.github.darkpandawarrior.threatwatch

import kotlinx.serialization.Serializable

// The feed's own routes (FeedRoute, StoryDetailRoute) live in :feature:feed. These two are owned here
// until their lanes replace the placeholders.

@Serializable
data object SubscriptionsRoute

@Serializable
data object DebugRoute
