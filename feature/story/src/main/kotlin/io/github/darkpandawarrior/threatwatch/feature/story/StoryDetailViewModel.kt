package io.github.darkpandawarrior.threatwatch.feature.story

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Story
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface StoryDetailState {
    data object Loading : StoryDetailState

    data class Loaded(val story: Story) : StoryDetailState

    data class Failed(val error: DataError) : StoryDetailState
}

@HiltViewModel
class StoryDetailViewModel
    @Inject
    constructor(
        private val news: NewsRepository,
        private val subscriptions: SubscriptionRepository,
        savedState: SavedStateHandle,
    ) : ViewModel() {
        // Type-safe navigation stores a route's properties in the SavedStateHandle under their own names.
        // `toRoute<StoryRoute>()` would do the same read, but it needs a real Bundle and so cannot run in a plain
        // unit test; the names are pinned by StoryRoute.Args and exercised on-device.
        val key: String = checkNotNull(savedState.get<String>(StoryRoute.Args.ACTIVITY_KEY)) { "StoryRoute.activityKey missing" }
        private val subscriptionId: String? = savedState.get<String>(StoryRoute.Args.SUBSCRIPTION_ID)

        /** What the card knew, shown while the full story loads. */
        val hintTitle: String? = savedState.get<String>(StoryRoute.Args.TITLE)
        val hintSection: String? = savedState.get<String>(StoryRoute.Args.SECTION)

        private val _state = MutableStateFlow<StoryDetailState>(StoryDetailState.Loading)
        val state: StateFlow<StoryDetailState> = _state.asStateFlow()

        init {
            load()
        }

        /** Loads the story; also the retry after a failure (a retry shows the skeleton again). */
        fun load() {
            _state.value = StoryDetailState.Loading
            viewModelScope.launch {
                _state.value =
                    when (val result = fetch()) {
                        is Outcome.Success -> StoryDetailState.Loaded(result.value)
                        is Outcome.Failure -> StoryDetailState.Failed(result.error)
                    }
            }
        }

        /** A match of a subscription when opened from one, else a plain feed story. */
        private suspend fun fetch(): Outcome<Story> = subscriptionId?.let { subscriptions.match(it, key) } ?: news.story(key)
    }
