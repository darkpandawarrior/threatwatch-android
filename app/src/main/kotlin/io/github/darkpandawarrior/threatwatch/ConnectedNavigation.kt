package io.github.darkpandawarrior.threatwatch

import io.github.darkpandawarrior.threatwatch.core.designsystem.navigation.navigateOnce
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Watch
import io.github.darkpandawarrior.threatwatch.core.domain.insight.encode
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FeedFiltersCodec
import io.github.darkpandawarrior.threatwatch.feature.feed.FeedViewModel
import io.github.darkpandawarrior.threatwatch.feature.feed.FilteredFeedDestination
import io.github.darkpandawarrior.threatwatch.feature.feed.FilteredFeedRoute
import io.github.darkpandawarrior.threatwatch.feature.story.StoryRoute
import io.github.darkpandawarrior.threatwatch.feature.subscriptions.SubscriptionDetailRoute
import io.github.darkpandawarrior.threatwatch.feature.subscriptions.SubscriptionEditorRoute
import io.github.darkpandawarrior.threatwatch.feature.subscriptions.SubscriptionsRoute

// The moves from one feature's screen to another's. Features only ask; the routes are joined here.

private const val SHOWN_FILTERS = "shownFilters"

/** Goes to [route], or back to it when it is the screen directly below, so two screens cannot pile up in a loop. */
private inline fun <reified T : Any> NavController.navigateOrReturn(route: T) {
    // A second tap, after the first has already brought the route to the front.
    if (currentBackStackEntry?.let { it.destination.hasRoute<T>() && it.toRoute<T>() == route } == true) return
    val below = previousBackStackEntry
    if (below != null && below.destination.hasRoute<T>() && below.toRoute<T>() == route) {
        popBackStack()
    } else {
        navigate(route)
    }
}

/**
 * Opens the stories for [filters]. The list directly below is gone back to only while it still shows exactly these:
 * its filters can be edited on screen, so what it opened with says nothing about what it lists now.
 */
internal fun NavController.openFiltered(filters: FeedFilters) {
    // A second tap, after the first has already brought these stories to the front.
    if (currentBackStackEntry?.listedFilters() == filters) return
    if (previousBackStackEntry?.listedFilters() == filters) {
        popBackStack()
    } else {
        navigateOnce(FilteredFeedRoute(FeedFiltersCodec.encode(filters)))
    }
}

/** What a filtered list on the stack is showing now; null for any other screen. */
private fun NavBackStackEntry.listedFilters(): FeedFilters? {
    if (!destination.hasRoute<FilteredFeedRoute>()) return null
    return FeedFiltersCodec.decode(savedStateHandle.get<String>(SHOWN_FILTERS) ?: toRoute<FilteredFeedRoute>().encodedFilters)
}

internal fun NavController.openSubscription(id: String) = navigateOrReturn(SubscriptionDetailRoute(id))

/** Opens the editor filled in from a list. Nothing is saved until the user saves it. */
internal fun NavController.openWatch(watch: Watch) {
    val seed = watch.seed ?: return
    navigateOnce(SubscriptionEditorRoute(prefill = seed.encode(), leftOut = watch.leftOut.map { it.name }))
}

/** An editor anywhere on the stack holds what the user typed. Popping it loses that without asking. */
internal fun NavController.holdsDraft(): Boolean = runCatching { getBackStackEntry<SubscriptionEditorRoute>() }.isSuccess

/**
 * The subscriptions list itself, not whatever the tab was last showing. A draft underneath is left where it is and
 * the list opens on top of it.
 */
internal fun NavController.openSubscriptions() {
    // An editor asks for the list only when what it was editing is gone, so there is nothing to come back to.
    if (currentDestination?.hasRoute<SubscriptionEditorRoute>() == true) popBackStack()
    if (holdsDraft()) {
        navigateOnce(SubscriptionsRoute)
        return
    }
    if (popBackStack<SubscriptionsRoute>(inclusive = false)) return
    navigateOnce(SubscriptionsRoute) { popUpTo(graph.findStartDestination().id) }
}

internal fun NavGraphBuilder.filteredFeedGraph(
    navController: NavController,
    onUnreadableFilters: () -> Unit = {},
    viewModel: @Composable () -> FeedViewModel = { hiltViewModel() },
) {
    composable<FilteredFeedRoute> { entry ->
        val feed = viewModel()
        val shown by feed.filters.collectAsStateWithLifecycle()
        // Kept on the entry, where a name tapped further up can read it.
        LaunchedEffect(shown) { entry.savedStateHandle[SHOWN_FILTERS] = FeedFiltersCodec.encode(shown) }
        FilteredFeedDestination(
            viewModel = feed,
            onBack = { navController.navigateUp() },
            onOpenStory = { card ->
                navController.navigateOnce(StoryRoute(activityKey = card.activityKey, title = card.title, section = card.sectionLabel))
            },
            onWatch = navController::openWatch,
            // Opened from the editor, the reader is already making a subscription.
            showWatch = rememberSaveable {
                navController.previousBackStackEntry?.destination?.hasRoute<SubscriptionEditorRoute>() != true
            },
            onUnreadableFilters = onUnreadableFilters,
        )
    }
}
