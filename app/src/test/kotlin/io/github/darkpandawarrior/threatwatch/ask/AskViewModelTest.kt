package io.github.darkpandawarrior.threatwatch.ask

import io.github.darkpandawarrior.threatwatch.core.domain.PauseEvent
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.testing.FakeAskEngine
import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.testing.MainDispatcherRule
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class AskViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val engine = FakeAskEngine()
    private val controls = FakeSubscriptionControls()

    private fun model() = AskViewModel(engine, FakeInsightRepository(), controls)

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
}
