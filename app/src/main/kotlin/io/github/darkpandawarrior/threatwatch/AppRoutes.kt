package io.github.darkpandawarrior.threatwatch

import kotlinx.serialization.Serializable

// The feed's route lives in :feature:feed, the story's in :feature:story, the subscriptions' in
// :feature:subscriptions. Only the debug route is owned here until its lane replaces the placeholder.

@Serializable
data object DebugRoute
