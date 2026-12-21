package io.github.darkpandawarrior.threatwatch

import kotlinx.serialization.Serializable

// The feed's route lives in :feature:feed, the story's in :feature:story, the subscriptions' in
// :feature:subscriptions, the alerts' in :feature:alerts. Only the debug route is owned here (the debug tab is compiled in
// only for debuggable builds).

@Serializable
data object DebugRoute
