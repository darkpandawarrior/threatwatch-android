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

    /** [since] is null when only the last week was read, so nothing is claimed about the time before it. */
    data class NothingNew(
        val since: Instant?,
    ) : BriefUi

    data object NotReached : BriefUi

    data object SignedOut : BriefUi

    /** [fresh] counts the new stories; [stories] holds them by key, to open the ones a line speaks of. */
    data class Ready(
        val since: Instant?,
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
        private val engine: AskEngine,
        private val insights: InsightRepository,
        private val visits: VisitLog,
        private val clock: Clock = Clock.systemUTC(),
    ) : ViewModel() {
        private val _brief = MutableStateFlow<BriefUi>(BriefUi.Loading)
        val brief: StateFlow<BriefUi> = _brief.asStateFlow()

        /** When the answer held was read. */
        private var answeredAt: Instant? = null
        private var seen: BriefUi? = null
        private var job: Job? = null

        /**
         * Reads what is new. An answer stays for [AGAIN_AFTER], so a turn of the phone or a story read and closed
         * does not replace it with "nothing new".
         */
        fun look() {
            val now = clock.instant()
            if (job?.isActive == true) return
            job =
                viewModelScope.launch {
                    val last = visits.lastVisit()
                    // Sign-out deletes the last visit, so this also drops what was held for the account that left.
                    if (last == null) {
                        _brief.value = BriefUi.FirstVisit
                        answeredAt = now
                    }
                    engine.refreshModel()
                    if (last == null) return@launch
                    val held = answeredAt?.let { Duration.between(it, now) }
                    // Negative when the clock was set back, and then the answer is not held.
                    if (held != null && !held.isNegative && held < AGAIN_AFTER) return@launch
                    val earliest = now - FURTHEST_BACK
                    // Null when the last visit is older than a week, or ahead of the clock.
                    val since = last.takeIf { !it.isBefore(earliest) && !it.isAfter(now) }
                    val from = since ?: earliest
                    when (val read = insights.storiesIn(from, now)) {
                        is Outcome.Failure -> {
                            _brief.value = BriefUi.NotReached
                            answeredAt = null
                        }
                        is Outcome.Success -> {
                            val fresh = read.value.stories.filter { it.publishedAt.isAfter(from) }
                            _brief.value = if (fresh.isEmpty()) BriefUi.NothingNew(since) else answer(since, fresh)
                            answeredAt = now
                        }
                    }
                }
        }

        private suspend fun answer(
            since: Instant?,
            fresh: List<Story>,
        ): BriefUi.Ready {
            val written = engine.brief(fresh.sortedByDescending { it.publishedAt }.map { it.activityKey })
            return BriefUi.Ready(since, written.lines, written.removed, written.source, fresh.size, fresh.associateBy { it.activityKey })
        }

        /** [shown] is on screen. A list the reader searched or filtered shows no brief. */
        fun onShown(shown: BriefUi) {
            if (shown == _brief.value) seen = shown
        }

        /**
         * The reader is leaving Now. Nothing is marked as seen unless the answer was on screen, and what is marked is
         * the time it was read, so a story published since then is still new next time.
         */
        fun left() {
            val read = answeredAt ?: return
            if (seen != _brief.value) return
            viewModelScope.launch { visits.visited(read) }
        }

        private companion object {
            val AGAIN_AFTER: Duration = Duration.ofMinutes(10)

            /** A visit older than this is answered with the last week only. */
            val FURTHEST_BACK: Duration = Duration.ofDays(7)
        }
    }
