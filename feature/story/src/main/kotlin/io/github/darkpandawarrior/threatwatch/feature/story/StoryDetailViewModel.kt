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
import io.github.darkpandawarrior.threatwatch.core.security.SecurityPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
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
        private val securityPolicy: SecurityPolicy,
        private val savedState: SavedStateHandle,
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

        /** Names of the sections the reader has folded. Empty, everything open, is how a story starts. */
        val collapsed: StateFlow<Set<String>> = savedState.getStateFlow(KEY_COLLAPSED, emptySet())

        /**
         * Whether the window must be `FLAG_SECURE` right now. While loading the marking is unknown, so it is
         * secure (fail closed); a failed load shows no report, so it is not; a loaded story follows its TLP.
         */
        val secureWindow: StateFlow<Boolean> =
            combine(_state, securityPolicy.screenProtectionEnabled) { state, enabled ->
                enabled &&
                    when (state) {
                        StoryDetailState.Loading -> securityPolicy.requiresSecureWindow(null)
                        is StoryDetailState.Failed -> false
                        is StoryDetailState.Loaded -> securityPolicy.requiresSecureWindow(state.story.tlp)
                    }
            }.stateIn(viewModelScope, SharingStarted.Eagerly, securityPolicy.screenProtectionEnabled.value)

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

        fun setCollapsed(sections: Set<String>) {
            savedState[KEY_COLLAPSED] = sections
        }

        /**
         * A match of a subscription when opened from one, else a plain feed story. The match endpoint answers "not
         * found" once the story no longer fits or the subscription is gone, while the story itself is still there.
         */
        private suspend fun fetch(): Outcome<Story> {
            val id = subscriptionId ?: return news.story(key)
            val match = subscriptions.match(id, key)
            return if (match.errorOrNull() == DataError.NotFound) news.story(key) else match
        }

        private companion object {
            const val KEY_COLLAPSED = "collapsedSections"
        }
    }
