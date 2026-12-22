package io.github.darkpandawarrior.threatwatch

import kotlinx.serialization.Serializable

// The feed's route lives in :feature:feed, the story's in :feature:story, the subscriptions' in
// :feature:subscriptions, the alerts' in :feature:alerts. The debug route is owned here (the debug tab is listed only
// where BuildConfig.DEBUG_MENU is on), and so are Settings and the pages under it.

@Serializable
data object DebugRoute

@Serializable
data object SettingsRoute

@Serializable
data object PrivacyRoute

@Serializable
data object LicencesRoute
