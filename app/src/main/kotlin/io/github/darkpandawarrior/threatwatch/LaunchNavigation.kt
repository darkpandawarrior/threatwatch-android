package io.github.darkpandawarrior.threatwatch

import io.github.darkpandawarrior.threatwatch.core.designsystem.navigation.navigateOnce
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.feature.feed.FeedRoute
import io.github.darkpandawarrior.threatwatch.feature.story.StoryRoute
import io.github.darkpandawarrior.threatwatch.feature.subscriptions.SubscriptionEditorRoute
import io.github.darkpandawarrior.threatwatch.feature.subscriptions.SubscriptionsRoute
import io.github.darkpandawarrior.threatwatch.launch.LaunchTarget

/** Opens a story from a list: the feed, a filtered one, a subscription's matches or an alert. */
internal fun NavController.openStory(
    card: StoryCard,
    subscriptionId: String? = null,
) = navigateOnce(StoryRoute(activityKey = card.activityKey, subscriptionId = subscriptionId, title = card.title, section = card.sectionLabel))

/** A tab: its own stack is put back, and the one left behind is kept. */
internal fun NavHostController.navigateTopLevel(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** A shortcut or widget link, landed on routes that already exist. */
internal fun NavHostController.openLaunch(
    target: LaunchTarget,
    onSearch: () -> Unit,
) {
    // A shortcut leaves Settings behind, or the tab it lands on would bring it back on top.
    popBackStack<SettingsRoute>(inclusive = true)
    when (target) {
        LaunchTarget.Search -> {
            navigateTopLevel(FeedRoute)
            onSearch()
        }
        LaunchTarget.Subscriptions -> navigateTopLevel(SubscriptionsRoute)
        LaunchTarget.NewSubscription -> {
            navigateTopLevel(SubscriptionsRoute)
            navigateOnce(SubscriptionEditorRoute())
        }
        is LaunchTarget.Story -> navigateOnce(StoryRoute(activityKey = target.activityKey))
    }
}
