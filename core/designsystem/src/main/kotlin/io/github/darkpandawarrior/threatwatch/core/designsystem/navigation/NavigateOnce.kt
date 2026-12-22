package io.github.darkpandawarrior.threatwatch.core.designsystem.navigation

import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.toRoute

/**
 * [NavController.navigate], unless exactly this screen is already in front. A double tap, or a tap that lands on a
 * screen still on its way out, would otherwise open the same story twice, and Back would seem to do nothing the first
 * time. Not `launchSingleTop`: when only the arguments differ, that keeps the entry's ViewModel and the old content.
 */
inline fun <reified T : Any> NavController.navigateOnce(
    route: T,
    noinline options: NavOptionsBuilder.() -> Unit = {},
) {
    val front = currentBackStackEntry
    if (front != null && front.destination.hasRoute<T>() && front.toRoute<T>() == route) return
    navigate(route, options)
}
