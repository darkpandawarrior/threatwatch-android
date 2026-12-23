package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import java.time.Duration
import java.time.Instant

/** Which subscriptions the list shows. */
enum class SubscriptionFilter { All, Active, Paused, DueSoon }

/** How the list is ordered. [Newest] is the order the server sends. */
enum class SubscriptionOrder { Newest, Oldest, NextFire, Name }

/**
 * What the user chose for the list. [held] maps a row toggled since that choice to whether it was paused before
 * the first tap. Such a row keeps its place, and stays listed, until the user chooses again or refreshes, so it
 * does not move away from under a finger that is still tapping.
 */
data class ListControls(
    val filter: SubscriptionFilter = SubscriptionFilter.All,
    val order: SubscriptionOrder = SubscriptionOrder.Newest,
    val held: Map<String, Boolean> = emptyMap(),
)

/** An active subscription is due soon when it fires within this, or is overdue. */
private val DUE_SOON_WINDOW: Duration = Duration.ofHours(24)

private fun Subscription.matches(
    filter: SubscriptionFilter,
    paused: Boolean,
    now: Instant,
): Boolean =
    when (filter) {
        SubscriptionFilter.All -> true
        SubscriptionFilter.Active -> !paused
        SubscriptionFilter.Paused -> paused
        // Realtime follows no schedule, so it is never due, whatever time the server holds for it.
        SubscriptionFilter.DueSoon -> !paused && cadence != Cadence.Realtime && nextFireAt?.isAfter(now.plus(DUE_SOON_WINDOW)) == false
    }

/** The switch position: the last tap if there was one, else what the list was loaded with. */
private fun Subscription.isPausedNow(pauseStates: Map<String, PauseUiState>): Boolean = pauseStates[id]?.desired ?: isPaused

/** How many of [items] each filter matches right now. */
internal fun filterCounts(
    items: List<Subscription>,
    pauseStates: Map<String, PauseUiState>,
    now: Instant,
): Map<SubscriptionFilter, Int> =
    SubscriptionFilter.entries.associateWith { filter -> items.count { it.matches(filter, it.isPausedNow(pauseStates), now) } }

/** The rows to draw, filtered and ordered. */
internal fun arrange(
    items: List<Subscription>,
    controls: ListControls,
    pauseStates: Map<String, PauseUiState>,
    now: Instant,
): List<Subscription> {
    val shown =
        items.filter { sub ->
            sub.matches(controls.filter, sub.isPausedNow(pauseStates), now) ||
                controls.held[sub.id]?.let { sub.matches(controls.filter, it, now) } == true
        }
    return when (controls.order) {
        SubscriptionOrder.Newest -> shown
        SubscriptionOrder.Oldest -> shown.sortedBy { it.createdAt }
        SubscriptionOrder.Name -> shown.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        // Paused rows will not fire, so they go last; then the unscheduled ("on demand") after the scheduled.
        SubscriptionOrder.NextFire ->
            shown.sortedWith(
                compareBy<Subscription> { controls.held[it.id] ?: it.isPausedNow(pauseStates) }
                    .thenBy(nullsLast()) { it.nextFireAt },
            )
    }
}
