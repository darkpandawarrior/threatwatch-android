package io.github.darkpandawarrior.threatwatch.feature.insights

/**
 * A screen outside the Radar tab that the command bar can go to; the host does the navigating. A new screen is a
 * line here, a title in `RadarCommands.kt` and a branch in the host.
 */
enum class AppScreen { Feed, Subscriptions, NewSubscription, Settings }
