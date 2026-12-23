package io.github.darkpandawarrior.threatwatch.feature.feed

import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.domain.insight.WindowSample
import io.github.darkpandawarrior.threatwatch.core.testing.FakeAskEngine
import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeVisitLog
import io.github.darkpandawarrior.threatwatch.core.testing.MainDispatcherRule
import io.github.darkpandawarrior.threatwatch.core.testing.story
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class BriefTest {
    @get:Rule val main = MainDispatcherRule()

    private val now = Instant.parse("2026-12-22T12:00:00Z")
    private val lastVisit = now.minus(Duration.ofHours(3))
    private val engine = FakeAskEngine()
    private val insights = FakeInsightRepository()
    private val visits = FakeVisitLog(lastVisit)

    private fun model() = BriefViewModel(engine, insights, visits, Clock.fixed(now, ZoneOffset.UTC))

    private fun serve(vararg ages: Pair<String, Long>) {
        val stories = ages.map { (key, hours) -> story(key).copy(publishedAt = now.minus(Duration.ofHours(hours))) }
        insights.window = { Outcome.Success(WindowSample(stories, stories.size)) }
    }

    @Test
    fun theFirstVisitSaysSoAndReadsNothing() =
        runTest {
            visits.last = null
            val brief = model()
            brief.look()
            advanceUntilIdle()
            assertEquals(BriefUi.FirstVisit, brief.brief.value)
            assertEquals(emptyList(), engine.briefedKeys)
            brief.left()
            advanceUntilIdle()
            assertEquals(now, visits.last)
        }

    @Test
    fun onlyStoriesPublishedSinceTheLastVisitAreBriefed() =
        runTest {
            serve("new" to 1, "old" to 5)
            val brief = model()
            brief.look()
            advanceUntilIdle()
            val ready = assertIs<BriefUi.Ready>(brief.brief.value)
            assertEquals(listOf(listOf("new")), engine.briefedKeys)
            assertEquals(1, ready.fresh)
            assertEquals(setOf("new"), ready.stories.keys)
        }

    @Test
    fun nothingNewIsSaidAsSuch() =
        runTest {
            serve("old" to 5)
            val brief = model()
            brief.look()
            advanceUntilIdle()
            assertEquals(BriefUi.NothingNew(lastVisit), brief.brief.value)
        }

    @Test
    fun aServerThatDoesNotAnswerKeepsTheLastVisit() =
        runTest {
            insights.window = { Outcome.Failure(DataError.Network.NoConnection) }
            val brief = model()
            brief.look()
            advanceUntilIdle()
            brief.left()
            advanceUntilIdle()
            assertEquals(BriefUi.NotReached, brief.brief.value)
            assertEquals(lastVisit, visits.last)
        }

    @Test
    fun comingBackSoonKeepsTheAnswer() =
        runTest {
            serve("new" to 1)
            val brief = model()
            brief.look()
            advanceUntilIdle()
            brief.left()
            advanceUntilIdle()
            brief.look()
            advanceUntilIdle()
            assertEquals(1, engine.briefedKeys.size)
            assertIs<BriefUi.Ready>(brief.brief.value)
        }
}
