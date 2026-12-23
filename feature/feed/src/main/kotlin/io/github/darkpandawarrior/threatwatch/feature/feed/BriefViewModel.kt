package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.darkpandawarrior.threatwatch.core.domain.InsightRepository
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.domain.ask.AskEngine
import io.github.darkpandawarrior.threatwatch.core.domain.ask.AskSource
import io.github.darkpandawarrior.threatwatch.core.domain.ask.BriefLine
import io.github.darkpandawarrior.threatwatch.core.domain.ask.ScreenAsk
import io.github.darkpandawarrior.threatwatch.core.domain.ask.VisitLog
import io.github.darkpandawarrior.threatwatch.core.model.Story
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What the sentence at the top of Now can say. */
@Immutable
sealed interface BriefUi {
    /** No sentence at all: a list shown without one, such as in a test of the list. */
    data object Hidden : BriefUi

    data object Loading : BriefUi

    data object FirstVisit : BriefUi

    data class NothingNew(
        val since: Instant,
    ) : BriefUi

    data object NotReached : BriefUi

    data object SignedOut : BriefUi

    /** [fresh] counts the new stories; [stories] holds them by key, to open the ones a line speaks of. */
    data class Ready(
        val since: Instant,
        val lines: List<BriefLine>,
        val removed: Int,
        val source: AskSource,
        val fresh: Int,
        val stories: Map<String, Story>,
    ) : BriefUi
}

/** Answers "what changed since I last looked?" and remembers when the reader last looked. */
@HiltViewModel
class BriefViewModel
    @Inject
    constructor(
        @ScreenAsk private val engine: AskEngine,
        private val insights: InsightRepository,
        private val visits: VisitLog,
        private val clock: Clock = Clock.systemUTC(),
    ) : ViewModel() {
        private val _brief = MutableStateFlow<BriefUi>(BriefUi.Loading)
        val brief: StateFlow<BriefUi> = _brief.asStateFlow()

        private var answeredAt: Instant? = null
        private var job: Job? = null

        /**
         * Reads what is new. An answer stays for [AGAIN_AFTER], so a turn of the phone or a story read and closed
         * does not replace it with "nothing new".
         */
        fun look() {
            val now = clock.instant()
            val held = answeredAt
            if (held != null && Duration.between(held, now) < AGAIN_AFTER) return
            if (job?.isActive == true) return
            job =
                viewModelScope.launch {
                    val since = visits.lastVisit()
                    if (since == null) {
                        _brief.value = BriefUi.FirstVisit
                        answeredAt = now
                        return@launch
                    }
                    when (val read = insights.storiesIn(maxOf(since, now - FURTHEST_BACK), now)) {
                        is Outcome.Failure -> _brief.value = BriefUi.NotReached
                        is Outcome.Success -> {
                            val fresh = read.value.stories.filter { it.publishedAt.isAfter(since) }
                            _brief.value = if (fresh.isEmpty()) BriefUi.NothingNew(since) else answer(since, fresh)
                            answeredAt = now
                        }
                    }
                }
        }

        private suspend fun answer(
            since: Instant,
            fresh: List<Story>,
        ): BriefUi.Ready {
            val written = engine.brief(fresh.map { it.activityKey })
            return BriefUi.Ready(since, written.lines, written.removed, written.source, fresh.size, fresh.associateBy { it.activityKey })
        }

        /** The reader is leaving Now. Nothing is marked as seen unless an answer was shown. */
        fun left() {
            if (answeredAt == null) return
            viewModelScope.launch { visits.visited(clock.instant()) }
        }

        private companion object {
            val AGAIN_AFTER: Duration = Duration.ofMinutes(10)

            /** A visit older than this is answered with the last week only. */
            val FURTHEST_BACK: Duration = Duration.ofDays(7)
        }
    }
