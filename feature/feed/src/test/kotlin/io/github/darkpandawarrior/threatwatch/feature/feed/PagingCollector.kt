package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.paging.AsyncPagingDataDiffer
import androidx.paging.PagingData
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListUpdateCallback
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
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
                object : DiffUtil.ItemCallback<StoryCard>() {
                    override fun areItemsTheSame(a: StoryCard, b: StoryCard) = a.activityKey == b.activityKey

                    override fun areContentsTheSame(a: StoryCard, b: StoryCard) = a == b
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

    fun collect(flow: Flow<PagingData<StoryCard>>) {
        scope.launch { flow.collectLatest { differ.submitData(it) } }
    }

    /** The activity keys currently on screen. */
    val keys: List<String> get() = differ.snapshot().items.map { it.activityKey }
}
