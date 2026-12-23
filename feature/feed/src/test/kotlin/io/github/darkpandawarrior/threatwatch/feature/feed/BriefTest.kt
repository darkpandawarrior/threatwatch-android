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
import java.time.ZoneId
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

    private var time = now
    private val clock =
        object : Clock() {
            override fun instant() = time

            override fun getZone() = ZoneOffset.UTC

            override fun withZone(zone: ZoneId) = this
        }

    private fun model() = BriefViewModel(engine, insights, visits, clock)

    /** What the screen does once an answer is on it, and then when the reader leaves. */
    private fun BriefViewModel.readAndLeave() {
        onShown(brief.value)
        left()
    }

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
            brief.readAndLeave()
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
            brief.readAndLeave()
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
            brief.readAndLeave()
            advanceUntilIdle()
            brief.look()
            advanceUntilIdle()
            assertEquals(1, engine.briefedKeys.size)
            assertIs<BriefUi.Ready>(brief.brief.value)
        }

    @Test
    fun whatIsMarkedSeenIsTheTimeItWasRead() =
        runTest {
            serve("new" to 1)
            val brief = model()
            brief.look()
            advanceUntilIdle()
            time = now.plus(Duration.ofMinutes(30))
            brief.readAndLeave()
            advanceUntilIdle()
            assertEquals(now, visits.last)
        }

    @Test
    fun aBriefThatWasNeverOnScreenMarksNothing() =
        runTest {
            serve("new" to 1)
            val brief = model()
            brief.look()
            advanceUntilIdle()
            brief.onShown(BriefUi.Hidden)
            brief.left()
            advanceUntilIdle()
            assertEquals(lastVisit, visits.last)
        }

    @Test
    fun aVisitOlderThanAWeekClaimsNothingBeforeThatWeek() =
        runTest {
            visits.last = now.minus(Duration.ofDays(30))
            serve("old" to 24 * 20)
            val brief = model()
            brief.look()
            advanceUntilIdle()
            assertEquals(BriefUi.NothingNew(since = null), brief.brief.value)
        }

    @Test
    fun aClockSetBackReadsTheLastWeekAgain() =
        runTest {
            serve("new" to 1)
            val brief = model()
            brief.look()
            advanceUntilIdle()
            brief.readAndLeave()
            advanceUntilIdle()

            time = now.minus(Duration.ofDays(1))
            serve("earlier" to 30)
            brief.look()
            advanceUntilIdle()

            val ready = assertIs<BriefUi.Ready>(brief.brief.value)
            assertEquals(null, ready.since)
            assertEquals(setOf("earlier"), ready.stories.keys)
        }

    @Test
    fun whatWasHeldForTheLastAccountIsNotShownAfterSignOut() =
        runTest {
            serve("new" to 1)
            val brief = model()
            brief.look()
            advanceUntilIdle()

            visits.forget()
            brief.look()
            advanceUntilIdle()

            assertEquals(BriefUi.FirstVisit, brief.brief.value)
        }
}
