package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.paging.LoadState
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.isOffline
import io.github.darkpandawarrior.threatwatch.core.model.toDataError
import java.time.Instant

/** How current the list under the masthead is. Only [Live] claims the server answered just now. */
sealed interface HeroStatus {
    data object Loading : HeroStatus

    data object Live : HeroStatus

    /** A saved copy, fetched at [at]. */
    data class Saved(val at: Instant) : HeroStatus

    data object NotUpdated : HeroStatus

    data object NotConnected : HeroStatus

    data object NotLoaded : HeroStatus

    /** A story count belongs to a list; the states with no list say none. */
    val showsCount: Boolean get() = this == Live || this is Saved || this == NotUpdated
}

/**
 * [previous] is kept while a list already on screen reloads, so a refresh does not flash another word before it
 * has an answer.
 */
fun heroStatus(
    refresh: LoadState,
    hasItems: Boolean,
    offlineSince: Instant?,
    previous: HeroStatus = HeroStatus.Live,
): HeroStatus =
    when {
        // An empty saved copy that has finished loading is still a saved copy, not a live list.
        offlineSince != null && (hasItems || refresh is LoadState.NotLoading) -> HeroStatus.Saved(offlineSince)
        refresh is LoadState.Error ->
            when {
                hasItems -> HeroStatus.NotUpdated
                refresh.error.toDataError().isOffline() -> HeroStatus.NotConnected
                else -> HeroStatus.NotLoaded
            }
        refresh is LoadState.Loading -> if (hasItems) previous else HeroStatus.Loading
        else -> HeroStatus.Live
    }
