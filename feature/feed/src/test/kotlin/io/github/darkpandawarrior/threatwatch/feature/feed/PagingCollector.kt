package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.paging.AsyncPagingDataDiffer
import androidx.paging.PagingData
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListUpdateCallback
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Plays the part of the UI's `LazyPagingItems`: collects the ViewModel's paging flow (taking only the
 * latest PagingData, like `collectAsLazyPagingItems`) and exposes what would be on screen.
 */
class PagingCollector(
    private val scope: CoroutineScope,
    dispatcher: CoroutineDispatcher,
) {
    private val differ =
        AsyncPagingDataDiffer(
            diffCallback =
                object : DiffUtil.ItemCallback<FeedRow>() {
                    override fun areItemsTheSame(a: FeedRow, b: FeedRow) = a.key == b.key

                    override fun areContentsTheSame(a: FeedRow, b: FeedRow) = a == b
                },
            updateCallback =
                object : ListUpdateCallback {
                    override fun onInserted(position: Int, count: Int) = Unit

                    override fun onRemoved(position: Int, count: Int) = Unit

                    override fun onMoved(fromPosition: Int, toPosition: Int) = Unit

                    override fun onChanged(position: Int, count: Int, payload: Any?) = Unit
                },
            mainDispatcher = dispatcher,
            workerDispatcher = dispatcher,
        )

    fun collect(flow: Flow<PagingData<FeedRow>>) {
        scope.launch { flow.collectLatest { differ.submitData(it) } }
    }

    /** Reads the last row until no further page arrives, as a user scrolling to the bottom would. */
    fun readToEnd() {
        scope.launch {
            var seen = 0
            while (differ.itemCount > seen) {
                seen = differ.itemCount
                differ.getItem(seen - 1)
                delay(1)
            }
        }
    }

    /** Every row on screen, day headings included. */
    val rows: List<FeedRow> get() = differ.snapshot().items

    /** The activity keys currently on screen. */
    val keys: List<String> get() = rows.filterIsInstance<FeedRow.Story>().map { it.key }
}
