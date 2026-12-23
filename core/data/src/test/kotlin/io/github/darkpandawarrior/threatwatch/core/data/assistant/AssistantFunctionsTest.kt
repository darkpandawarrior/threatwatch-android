package io.github.darkpandawarrior.threatwatch.core.data.assistant

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.darkpandawarrior.threatwatch.core.data.device.FlagStore
import io.github.darkpandawarrior.threatwatch.core.data.settings.AppSettings
import io.github.darkpandawarrior.threatwatch.core.domain.CardSample
import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.testing.card
import io.github.darkpandawarrior.threatwatch.core.testing.story
import io.github.darkpandawarrior.threatwatch.core.testing.subscription
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private val NEXT = Instant.parse("2026-12-24T09:00:00Z")

class AssistantFunctionsTest {
    @get:Rule val tmp = TemporaryFolder()

    private val flag = FlagStore()
    private val insights =
        FakeInsightRepository().apply {
            subscriptions = { Outcome.Success(listOf(subscription("1", name = "Banks", nextFireAt = NEXT))) }
        }
    private val news = FakeNewsRepository()
    private val controls = FakeSubscriptionControls()

    private fun TestScope.settings() =
        AppSettings(PreferenceDataStoreFactory.create(scope = backgroundScope) { tmp.root.resolve("s.preferences_pb") })

    private fun functions(settings: AppSettings) =
        AssistantFunctions(settings, flag, insights, news, controls, Clock.fixed(NEXT, ZoneOffset.UTC))

    private suspend fun refusal(call: suspend () -> Unit) = assertFailsWith<AssistantRefused> { call() }.reason

    @Test
    fun `it is refused while switched off, signed out or locked, before anything is read`() =
        runTest {
            val settings = settings()
            val functions = functions(settings)
            assertEquals(AssistantRefused.Reason.SwitchedOff, refusal { functions.nextAlert("Banks") })

            settings.setAssistantAccess(true)
            flag.setSignedOut(true)
            assertEquals(AssistantRefused.Reason.SignedOut, refusal { functions.latestTitles("Banks") })

            flag.setSignedOut(false)
            settings.setAppLock(true)
            assertEquals(AssistantRefused.Reason.Locked, refusal { functions.setPaused("Banks", true) })

            assertEquals(0, insights.subscriptionCalls)
            assertEquals(emptyList(), controls.pauseCalls)
        }

    @Test
    fun `only an exact name finds a watch`() =
        runTest {
            val functions = functions(settings().apply { setAssistantAccess(true) })

            assertEquals("The next alert for Banks is due at $NEXT.", functions.nextAlert("Banks"))
            listOf("banks", "Bank", "Nobody").forEach { name ->
                assertEquals(AssistantRefused.Reason.NoSuchWatch, refusal { functions.setPaused(name, true) })
            }
            assertEquals(emptyList(), controls.pauseCalls)
        }

    @Test
    fun `a restricted story is never named`() =
        runTest {
            val functions = functions(settings().apply { setAssistantAccess(true) })
            val markings = listOf(Tlp.Red, Tlp.AmberStrict, Tlp.Amber, Tlp.Unknown, Tlp.Green, Tlp.Clear)
            insights.result = { Outcome.Success(CardSample(markings.map { card(it.name) }, markings.size)) }
            news.storyResults.addAll(markings.map { Outcome.Success(story(it.name).copy(tlp = it)) })

            assertEquals(listOf("Title Green", "Title Clear"), functions.latestTitles("Banks"))
        }

    @Test
    fun `nothing is handed over when sign-out lands while it is being read`() =
        runTest {
            val functions = functions(settings().apply { setAssistantAccess(true) })
            insights.result = {
                flag.setSignedOut(true)
                Outcome.Success(CardSample(emptyList(), 0))
            }

            assertEquals(AssistantRefused.Reason.SignedOut, refusal { functions.latestTitles("Banks") })
        }

    @Test
    fun `a pause undone while it was in flight is not reported as done`() =
        runTest {
            val functions = functions(settings().apply { setAssistantAccess(true) })
            val answer = async { functions.setPaused("Banks", paused = true) }
            controls.pauseStates.first { "1" in it }

            controls.setState("1", PauseUiState(desired = false, confirmed = false, syncing = false))

            assertEquals("Banks is not paused. It was changed again while this was being sent.", answer.await())
        }

    @Test
    fun `pause goes through the same controls as the switch on screen`() =
        runTest {
            val functions = functions(settings().apply { setAssistantAccess(true) })

            val answer = functions.setPaused("Banks", paused = true)

            assertEquals(listOf("1" to true), controls.pauseCalls)
            // The fake never settles, so the answer does not claim it did.
            assertEquals("Asked for Banks to be paused. The server has not confirmed it yet.", answer)
        }
}
