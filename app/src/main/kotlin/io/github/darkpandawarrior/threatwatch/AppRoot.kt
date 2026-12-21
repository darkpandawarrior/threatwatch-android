package io.github.darkpandawarrior.threatwatch

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.EmptyState
import io.github.darkpandawarrior.threatwatch.core.data.push.ThreatWatchChannels
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.SharedScopes
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.motionSpatialSpring
import io.github.darkpandawarrior.threatwatch.core.designsystem.permission.NotificationPermissionBanner
import io.github.darkpandawarrior.threatwatch.feature.alerts.AlertsRoute
import io.github.darkpandawarrior.threatwatch.feature.alerts.alertsGraph
import io.github.darkpandawarrior.threatwatch.feature.debug.DebugDestination
import io.github.darkpandawarrior.threatwatch.feature.feed.FeedDestination
import io.github.darkpandawarrior.threatwatch.feature.feed.FeedRoute
import io.github.darkpandawarrior.threatwatch.feature.story.StoryDetailDestination
import io.github.darkpandawarrior.threatwatch.feature.story.StoryRoute
import io.github.darkpandawarrior.threatwatch.feature.subscriptions.SubscriptionsRoute
import io.github.darkpandawarrior.threatwatch.feature.subscriptions.subscriptionsGraph
import kotlin.reflect.KClass

private data class TopLevel(
    val route: Any,
    val routeClass: KClass<*>,
    val labelRes: Int,
    val icon: ImageVector,
)

/** Bottom navigation. Debug is compiled in but only listed in debuggable builds. */
private val topLevelDestinations: List<TopLevel> =
    buildList {
        add(TopLevel(FeedRoute, FeedRoute::class, R.string.nav_feed, Icons.Filled.Home))
        add(TopLevel(SubscriptionsRoute, SubscriptionsRoute::class, R.string.nav_subscriptions, Icons.Filled.Notifications))
        if (BuildConfig.DEBUG) add(TopLevel(DebugRoute, DebugRoute::class, R.string.nav_debug, Icons.Filled.Settings))
    }

/**
 * The app shell: bottom navigation over a type-safe NavHost, all wrapped in one `SharedTransitionLayout`
 * so a story card's title and section chip fly into the detail screen. Destination transitions use the
 * expressive spatial spring (and are cut under reduced motion); predictive back is enabled in the manifest.
 * The shared-bounds wiring is adapted from the Mileway app's root.
 */
@Composable
fun AppRoot() {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val showBottomBar = destination?.hierarchy?.any { d -> topLevelDestinations.any { d.hasRoute(it.routeClass) } } == true
    val reduced = LocalReducedMotion.current
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val spatial = motionSpatialSpring<Float>(reduced)

    val enter: EnterTransition = if (reduced) EnterTransition.None else fadeIn(effects) + scaleIn(spatial, initialScale = 0.96f)
    val exit: ExitTransition = if (reduced) ExitTransition.None else fadeOut(effects)
    val popEnter: EnterTransition = if (reduced) EnterTransition.None else fadeIn(effects) + scaleIn(spatial, initialScale = 1.04f)
    val popExit: ExitTransition = if (reduced) ExitTransition.None else fadeOut(effects) + scaleOut(spatial, targetScale = 0.96f)

    val shell: ShellViewModel = hiltViewModel()
    val permissionRequested by shell.notificationPermissionRequested.collectAsStateWithLifecycle()
    val showPermissionBanner =
        destination?.hasRoute(SubscriptionsRoute::class) == true || destination?.hasRoute(AlertsRoute::class) == true
    val alertToOpen by shell.alertToOpen.collectAsStateWithLifecycle()

    // Crash context: which screen (and subscription) the user is on, kept current so a fatal crash carries it.
    DisposableEffect(navController, shell) {
        val listener =
            NavController.OnDestinationChangedListener { _, dest, args ->
                shell.onDestination(dest.route) { key -> runCatching { args?.getString(key) }.getOrNull() }
            }
        navController.addOnDestinationChangedListener(listener)
        onDispose { navController.removeOnDestinationChangedListener(listener) }
    }

    Scaffold(
        bottomBar = {
            Column {
                // Over Subscriptions and Alerts, where a missing notification permission matters most.
                if (showPermissionBanner) {
                    permissionRequested?.let { requested ->
                        NotificationPermissionBanner(
                            wasRequested = requested,
                            onRequested = shell::onNotificationPermissionRequested,
                            channelId = ThreatWatchChannels.ALERTS,
                        )
                    }
                }
                AnimatedVisibility(
                    visible = showBottomBar,
                    enter = if (reduced) EnterTransition.None else slideInVertically(motionSpatialSpring(false)) { it },
                    exit = if (reduced) ExitTransition.None else slideOutVertically(motionSpatialSpring(false)) { it },
                ) {
                    NavigationBar {
                        topLevelDestinations.forEach { top ->
                            NavigationBarItem(
                                selected = destination?.hierarchy?.any { it.hasRoute(top.routeClass) } == true,
                                onClick = { navController.navigateTopLevel(top.route) },
                                icon = { Icon(top.icon, contentDescription = null) },
                                label = { Text(stringResource(top.labelRes)) },
                            )
                        }
                    }
                }
            }
        },
    ) { inner ->
        // Only the bottom inset is applied: each screen handles the status bar itself (the feed's hero
        // draws behind it), so applying the top here would leave an empty band above the header.
        SharedTransitionLayout(Modifier.fillMaxSize().padding(bottom = inner.calculateBottomPadding())) {
            val sharedTransition = this
            NavHost(
                navController = navController,
                startDestination = FeedRoute,
                modifier = Modifier.fillMaxSize(),
                enterTransition = { enter },
                exitTransition = { exit },
                popEnterTransition = { popEnter },
                popExitTransition = { popExit },
            ) {
                composable<FeedRoute> {
                    FeedDestination(
                        onOpenStory = { card ->
                            navController.navigate(StoryRoute(activityKey = card.activityKey, title = card.title, section = card.sectionLabel))
                        },
                        scopes = SharedScopes(sharedTransition, this),
                    )
                }
                composable<StoryRoute> {
                    StoryDetailDestination(onBack = navController::navigateUp, scopes = SharedScopes(sharedTransition, this))
                }
                subscriptionsGraph(
                    navController = navController,
                    sharedTransition = sharedTransition,
                    onOpenStory = { subscriptionId, card ->
                        navController.navigate(
                            StoryRoute(activityKey = card.activityKey, subscriptionId = subscriptionId, title = card.title, section = card.sectionLabel),
                        )
                    },
                )
                alertsGraph(
                    sharedTransition = sharedTransition,
                    onBack = navController::navigateUp,
                    onOpenStory = { subscriptionId, card ->
                        navController.navigate(
                            StoryRoute(activityKey = card.activityKey, subscriptionId = subscriptionId, title = card.title, section = card.sectionLabel),
                        )
                    },
                )
                if (BuildConfig.DEBUG) {
                    composable<DebugRoute> { DebugDestination(notificationPermissionRequested = permissionRequested == true) }
                }
            }
            // The ONE route from a notification tap to the alerts screen (no navDeepLink on the NavHost, or
            // Navigation would handle intent.data too and navigate twice). After the NavHost so the graph exists.
            LaunchedEffect(alertToOpen) {
                alertToOpen?.let { target ->
                    navController.navigate(AlertsRoute(target.subscriptionId, target.windowId)) { launchSingleTop = true }
                    shell.onAlertOpened(target)
                }
            }
        }
    }
}

/** Standard bottom-nav behaviour: one copy of each tab, state kept when switching away and back. */
private fun NavHostController.navigateTopLevel(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
