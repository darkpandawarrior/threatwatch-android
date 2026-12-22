package io.github.darkpandawarrior.threatwatch

import io.github.darkpandawarrior.threatwatch.core.designsystem.navigation.navigateOnce
import androidx.navigation.NavController
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.feature.alerts.AlertsRoute

/**
 * Opens the stories behind one notification. An alerts screen already on the stack is removed, with whatever
 * was opened from it. Not `launchSingleTop`: that keeps the entry's ViewModel, which would go on showing the
 * earlier window. With an editor on the stack nothing is removed, so a notification never destroys a draft.
 */
internal fun NavController.openAlert(target: AlertTarget) {
    val route = AlertsRoute(target.subscriptionId, target.windowId)
    if (holdsDraft()) {
        navigateOnce(route)
    } else {
        navigate(route) { popUpTo<AlertsRoute> { inclusive = true } }
    }
}
