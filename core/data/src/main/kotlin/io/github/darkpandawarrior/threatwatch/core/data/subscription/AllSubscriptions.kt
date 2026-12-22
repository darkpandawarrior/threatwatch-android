package io.github.darkpandawarrior.threatwatch.core.data.subscription

import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome

/** The API stops at this offset, so no row past the page that starts there can be read. */
private const val LAST_OFFSET = 10_000

/** Also what ends the walk when a server never stops promising more. */
private const val MAX_PAGES = LAST_OFFSET / MAX_PAGE_LIMIT + 1

/**
 * The API has no GET-one and no counts, so the lookup, the radar and the tile all read the list to its end.
 * [page] makes one request; [until] stops early once a wanted row has arrived. A list that cannot be completed
 * is a failure: from part of it, something watched could look unwatched and a count would be wrong.
 */
internal suspend fun <T : Any> allSubscriptions(
    until: (T) -> Boolean = { false },
    page: suspend (limit: Int, offset: Int) -> Outcome<OffsetPage<T>>,
): Outcome<List<T>> {
    val all = mutableListOf<T>()
    repeat(MAX_PAGES) {
        val next =
            when (val result = page(MAX_PAGE_LIMIT, all.size)) {
                is Outcome.Failure -> return result
                is Outcome.Success -> result.value
            }
        all += next.items
        if (!next.hasNext || next.items.any(until)) return Outcome.Success(all)
        if (next.items.isEmpty()) return Outcome.Failure(DataError.Network.Unknown)
    }
    return Outcome.Failure(DataError.Network.Unknown)
}
