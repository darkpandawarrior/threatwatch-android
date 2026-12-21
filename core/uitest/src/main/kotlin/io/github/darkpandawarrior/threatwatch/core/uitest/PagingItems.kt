package io.github.darkpandawarrior.threatwatch.core.uitest

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import kotlinx.coroutines.flow.flowOf

/**
 * A [LazyPagingItems] holding exactly [items] in the given load states, for screen tests that need a paged list
 * without a ViewModel: `refresh = LoadState.Loading` is the first-load skeleton, `refresh = LoadState.Error(..)` the
 * failed state, `append = LoadState.Error(..)` a failed next page.
 */
@Composable
fun <T : Any> pagingItemsOf(
    items: List<T>,
    refresh: LoadState = LoadState.NotLoading(endOfPaginationReached = true),
    append: LoadState = LoadState.NotLoading(endOfPaginationReached = true),
): LazyPagingItems<T> {
    val flow =
        remember(items, refresh, append) {
            flowOf(
                PagingData.from(
                    data = items,
                    sourceLoadStates =
                        LoadStates(
                            refresh = refresh,
                            prepend = LoadState.NotLoading(endOfPaginationReached = true),
                            append = append,
                        ),
                ),
            )
        }
    return flow.collectAsLazyPagingItems()
}
