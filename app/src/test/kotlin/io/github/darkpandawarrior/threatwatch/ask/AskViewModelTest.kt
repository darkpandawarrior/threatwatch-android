package io.github.darkpandawarrior.threatwatch.ask

import io.github.darkpandawarrior.threatwatch.core.domain.PauseEvent
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.testing.FakeAskEngine
import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.testing.MainDispatcherRule
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class AskViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val engine = FakeAskEngine()
    private val controls = FakeSubscriptionControls()

    private val news = FakeNewsRepository()

    private fun model() = AskViewModel(engine, FakeInsightRepository(), controls, news)

    @Test
    fun aRefusedPauseIsSaidOnce() =
        runTest {
            val ask = model()
            ask.setPaused("s1", "India watch", true)
            advanceUntilIdle()
            assertNull(ask.pauseFailed.value)

            controls.emit(PauseEvent.Failed("s1"))
            advanceUntilIdle()
            assertEquals("s1" to "India watch", ask.pauseFailed.value)

            ask.onPauseFailureShown("s1")
            advanceUntilIdle()
            assertNull(ask.pauseFailed.value)
        }

    @Test
    fun aPauseThatWentThroughDoesNotClaimALaterFailure() =
        runTest {
            val ask = model()
            ask.setPaused("s1", "India watch", true)
            advanceUntilIdle()
            controls.setState("s1", PauseUiState(desired = true, confirmed = true, syncing = false))
            advanceUntilIdle()

            controls.emit(PauseEvent.Failed("s1"))
            advanceUntilIdle()

            assertNull(ask.pauseFailed.value)
        }

    @Test
    fun typedWordsGoToTheEngineAndWaitForNowToTakeThem() =
        runTest {
            val ask = model()
            ask.understand("clinics this week")
            advanceUntilIdle()

            assertEquals(listOf("clinics this week"), engine.understoodWords)
            assertEquals("clinics this week", ask.pending.value?.query?.text)
            ask.onPendingTaken()
            assertNull(ask.pending.value)
        }

    @Test
    fun aSlowReadingOfOlderWordsNeverReplacesANewerQuestion() =
        runTest {
            engine.understandDelayMs = { if (it == "banks") 5_000 else 10 }
            val ask = model()
            ask.understand("banks")
            advanceTimeBy(100)
            ask.understand("hospitals")
            advanceUntilIdle()

            assertEquals("hospitals", ask.pending.value?.query?.text)
        }

    @Test
    fun aSlowReadingNeverReplacesANewerPlainSearch() =
        runTest {
            engine.understandDelayMs = { 5_000 }
            val ask = model()
            ask.understand("banks")
            advanceTimeBy(100)
            ask.search("ransom")
            advanceUntilIdle()

            assertEquals("ransom", ask.pending.value?.query?.text)
        }

    /** What the sheet was given, in order, while it was open. */
    private fun TestScope.shown(ask: AskViewModel): List<AskMatches?> =
        mutableListOf<AskMatches?>().also { seen -> backgroundScope.launch { ask.matches.collect { seen += it } } }

    @Test
    fun storiesFollowTheTypingWithOneRequestForABurst() =
        runTest {
            val ask = model()
            shown(ask)
            listOf("ra", "ran", "rans").forEach {
                ask.onWords(it)
                advanceTimeBy(100)
            }
            advanceUntilIdle()
            assertEquals(listOf("rans"), news.searchCalls)
            assertEquals("rans", ask.matches.value?.words)

            ask.onWords("ransom")
            advanceUntilIdle()
            assertEquals(listOf("rans", "ransom"), news.searchCalls)
            assertEquals("ransom", ask.matches.value?.words)
            assertEquals(1, ask.matches.value?.count)
        }

    @Test
    fun aSlowAnswerForOlderWordsNeverReplacesTheNewerOne() =
        runTest {
            news.searchDelayMs = { if (it == "rans") 5_000 else 10 }
            val ask = model()
            val seen = shown(ask)
            ask.onWords("rans")
            advanceTimeBy(400)
            ask.onWords("ransom")
            advanceTimeBy(10_000)
            runCurrent()

            assertEquals(listOf("rans", "ransom"), news.searchCalls)
            assertEquals(listOf("ransom"), news.searchCompleted)
            assertEquals(listOf("ransom"), seen.mapNotNull { it?.words })
        }

    @Test
    fun oneLetterAndAnEmptyBoxAskNothing() =
        runTest {
            val ask = model()
            shown(ask)
            ask.onWords("r")
            advanceUntilIdle()
            ask.onWords(" ")
            advanceUntilIdle()
            assertEquals(emptyList(), news.searchCalls)
            assertNull(ask.matches.value)
        }

    @Test
    fun aFailedSearchHasNoCountAndNoStories() =
        runTest {
            news.searchResult = { Outcome.Failure(DataError.Network.NoConnection) }
            val ask = model()
            shown(ask)
            ask.onWords("ransom")
            advanceUntilIdle()
            assertEquals(AskMatches("ransom", emptyList(), null), ask.matches.value)
        }
}
