package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.paging.LoadState
import io.github.darkpandawarrior.threatwatch.core.domain.LiveState
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.isOffline
import io.github.darkpandawarrior.threatwatch.core.model.toDataError
import java.time.Instant

/** How current the list under the header is. Only [Live] claims the server answered just now. */
sealed interface HeroStatus {
    data object Loading : HeroStatus

    data object Live : HeroStatus

    /** A saved copy, fetched at [at]. */
    data class Saved(val at: Instant) : HeroStatus

    data object NotUpdated : HeroStatus

    data object NotConnected : HeroStatus

    data object NotLoaded : HeroStatus

    /** Nothing is asked of the server, so nothing is on its way. */
    data object SignedOut : HeroStatus

    /** A narrowed list: no check speaks for it, so it says when it was loaded, at [at]. */
    data class Loaded(val at: Instant) : HeroStatus

    /** A story count belongs to a list; the states with no list say none. */
    val showsCount: Boolean get() = this == Live || this is Saved || this is Loaded || this == NotUpdated
}

/**
 * Live only when [live] has an answer under two intervals old at [now] and the list is not [narrowed]; a narrowed
 * list says when it was [loadedAt] instead. A reload of a list on screen is judged the
 * same way, except that after a failure it keeps saying so ([previous]) until the reload has an answer.
 */
fun heroStatus(
    refresh: LoadState,
    hasItems: Boolean,
    offlineSince: Instant?,
    live: LiveState,
    now: Instant,
    previous: HeroStatus = HeroStatus.Live,
    narrowed: Boolean = false,
    loadedAt: Instant? = null,
): HeroStatus =
    when {
        live.signedOut -> HeroStatus.SignedOut
        // An empty saved copy that has finished loading is still a saved copy, not a live list.
        offlineSince != null && (hasItems || refresh is LoadState.NotLoading) -> HeroStatus.Saved(offlineSince)
        refresh is LoadState.Error ->
            when {
                hasItems -> HeroStatus.NotUpdated
                refresh.error.toDataError().isOffline() -> HeroStatus.NotConnected
                else -> HeroStatus.NotLoaded
            }
        refresh is LoadState.Loading && !hasItems -> HeroStatus.Loading
        // The live check reads the head of the plain feed only, so it vouches for nothing narrower.
        narrowed && !(refresh is LoadState.Loading && previous == HeroStatus.NotUpdated) -> loadedAt?.let(HeroStatus::Loaded) ?: HeroStatus.Loading
        refresh is LoadState.Loading && previous == HeroStatus.NotUpdated -> HeroStatus.NotUpdated
        live.lastSuccessAt == null -> HeroStatus.Loading
        live.isLive(now) -> HeroStatus.Live
        else -> HeroStatus.NotUpdated
    }
