package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.paging.AsyncPagingDataDiffer
import androidx.paging.PagingData
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListUpdateCallback
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Plays the part of the UI's `LazyPagingItems` (the same approach as the feed's tests): collects the paging flow,
 * taking only the latest PagingData like `collectAsLazyPagingItems`, and exposes what would be on screen as [keys].
 * It does not use `asSnapshot`, which hangs against `cachedIn(viewModelScope)` on the test Main dispatcher.
 */
class PagingCollector<T : Any>(
    private val scope: CoroutineScope,
    dispatcher: CoroutineDispatcher,
    private val key: (T) -> String,
) {
    private val differ =
        AsyncPagingDataDiffer(
            diffCallback =
                object : DiffUtil.ItemCallback<T>() {
                    override fun areItemsTheSame(a: T, b: T) = key(a) == key(b)

                    override fun areContentsTheSame(a: T, b: T) = a == b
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

    fun collect(flow: Flow<PagingData<T>>) {
        scope.launch { flow.collectLatest { differ.submitData(it) } }
    }

    val keys: List<String> get() = differ.snapshot().items.map(key)
}
