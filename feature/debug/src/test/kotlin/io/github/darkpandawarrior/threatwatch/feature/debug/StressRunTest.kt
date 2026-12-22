package io.github.darkpandawarrior.threatwatch.feature.debug

import io.github.darkpandawarrior.threatwatch.core.domain.PauseUiState
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.network.BackendConfig
import io.github.darkpandawarrior.threatwatch.core.network.BackendControls
import io.github.darkpandawarrior.threatwatch.core.network.NoOpBackendControls
import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeLiveCheck
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.testing.subscription
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StressRunTest {
    private val insights = FakeInsightRepository()
    private val controls = FakeSubscriptionControls()
    private val subscriptions = FakeSubscriptionRepository()

    private fun stress(backend: BackendControls) =
        StressRun(backend, FakeNewsRepository(), subscriptions, insights, controls, FakeLiveCheck())

    private class Fake : BackendControls {
        override val isFake = true
        override val config = MutableStateFlow(BackendConfig(latencyMs = 250, subscriptionCount = 50))
        override val seededPush = null

        override fun update(transform: (BackendConfig) -> BackendConfig) = config.update(transform)

        override fun expireTokenNow() = Unit

        override fun publishNow() = Unit
    }

    @Test
    fun `a backend that is not the fake is never touched`() =
        runTest {
            val report = stress(NoOpBackendControls).run(seed = 1)

            assertFalse(report.passed)
            assertEquals(0, insights.subscriptionCalls)
            assertTrue(controls.pauseCalls.isEmpty() && controls.deleteCalls.isEmpty())
        }

    @Test
    fun `a switch that ends unlike the server fails the run, and the settings are put back`() =
        runTest {
            val backend = Fake()
            insights.subscriptions = { Outcome.Success(listOf(subscription("a", "Watch", isPaused = false))) }
            controls.setState("a", PauseUiState(desired = true, confirmed = true, syncing = false))

            val report = stress(backend).run(seed = 1, steps = 0)

            assertTrue(report.problems.single().startsWith("1 switches differ from the server"), report.problems.toString())
            assertEquals(BackendConfig(latencyMs = 250, subscriptionCount = 50), backend.config.value)
        }

    @Test
    fun `it deletes what it created, answers lost included, and nothing of the reader's own`() =
        runTest {
            // Every create reaches the server and its answer is lost, so the run learns no id.
            subscriptions.createResult = { Outcome.Failure(DataError.Network.Timeout) }
            val own = subscription("own", "Stress on our suppliers")
            insights.subscriptions = {
                Outcome.Success(listOf(own) + subscriptions.createCalls.mapIndexed { i, draft -> subscription("lost-$i", draft.name) })
            }

            stress(Fake()).run(seed = 1)

            assertTrue(subscriptions.createCalls.isNotEmpty(), "this seed creates nothing")
            assertEquals(List(subscriptions.createCalls.size) { "lost-$it" }, controls.deleteCalls)
        }
}
