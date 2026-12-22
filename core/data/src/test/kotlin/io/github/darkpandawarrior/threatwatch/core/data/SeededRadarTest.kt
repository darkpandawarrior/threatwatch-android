package io.github.darkpandawarrior.threatwatch.core.data

import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionCache
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Change
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Comparison
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Coverage
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Standout
import io.github.darkpandawarrior.threatwatch.core.domain.insight.compareWindows
import io.github.darkpandawarrior.threatwatch.core.domain.insight.coverage
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.network.BaseUrlInterceptor
import io.github.darkpandawarrior.threatwatch.core.network.NetworkFactory
import io.github.darkpandawarrior.threatwatch.core.network.auth.AuthInterceptor
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionFlagStore
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import io.github.darkpandawarrior.threatwatch.core.network.auth.TokenAuthenticator
import io.github.darkpandawarrior.threatwatch.core.networkfake.FakeBackend
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/** The radar's reads and rules against the seeded backend, so that nothing quoted about the demo data is a guess. */
class SeededRadarTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val backend = FakeBackend().also { fake -> fake.update { it.copy(latencyMs = 0) } }
    private val session =
        SessionManager(
            backend,
            object : SessionFlagStore {
                private val flag = MutableStateFlow(false)
                override val signedOut: Flow<Boolean> = flag

                override suspend fun setSignedOut(value: Boolean) {
                    flag.value = value
                }
            },
            scope,
        )
    private val repository =
        InsightRepositoryImpl(
            NetworkFactory.api(
                NetworkFactory.okHttpClient(
                    BaseUrlInterceptor(backend),
                    AuthInterceptor(session),
                    TokenAuthenticator(session),
                    logToConsole = false,
                ),
            ),
            NoOpErrorReporter,
            SubscriptionCache(),
        )
    private val now = Instant.now().truncatedTo(ChronoUnit.SECONDS)

    @After
    fun close() {
        backend.shutdown()
        scope.cancel()
    }

    private fun <T> Outcome<T>.value(): T = (this as Outcome.Success).value

    private suspend fun compare(window: Duration) =
        compareWindows(
            repository.storiesIn(now - window, now).value(),
            repository.storiesIn(now - window - window, now - window).value(),
        )

    private fun Comparison.rows(): List<Standout> = (this as Comparison.Compared).rows

    @Test
    fun `seven days has T1190 up from one to five`() =
        runBlocking {
            val row = compare(Duration.ofDays(7)).rows().single { it.name == "T1190" || "T1190" in it.alsoNamed.map { also -> also.second } }
            assertEquals("T1190", row.name)
            assertEquals(Triple(Change.Up, 5, 1), Triple(row.change, row.now, row.before))
        }

    @Test
    fun `one day and thirty days have nothing to compare`() =
        runBlocking {
            val day = compare(Duration.ofHours(24))
            val month = compare(Duration.ofDays(30))
            assertTrue("24 hours gave $day", day !is Comparison.Compared)
            assertTrue("30 days gave $month", month !is Comparison.Compared)
        }

    @Test
    fun `the subscription to everything keeps the radar quiet, and without it something is unwatched`() =
        runBlocking {
            val rows = compare(Duration.ofDays(7)).rows()
            val subscriptions = repository.allSubscriptions().value()
            val labels = backendLabels()
            assertTrue(rows.all { it.coverage(subscriptions, labels) == Coverage.Silent })
            val others = subscriptions.filterNot { it.name == "All" }
            assertTrue(others.size < subscriptions.size)
            assertTrue(rows.any { it.coverage(others, labels) == Coverage.Uncovered })
        }

    private suspend fun backendLabels(): Map<String, String> =
        NetworkFactory
            .api(
                NetworkFactory.okHttpClient(
                    BaseUrlInterceptor(backend),
                    AuthInterceptor(session),
                    TokenAuthenticator(session),
                    logToConsole = false,
                ),
            ).getSections()
            .items
            .associate { it.key to it.label }
}
