package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import androidx.paging.PagingData
import kotlinx.coroutines.Dispatchers
import io.github.darkpandawarrior.threatwatch.core.security.SecretBox
import androidx.room.Room
import io.github.darkpandawarrior.threatwatch.core.data.NoOpErrorReporter
import io.github.darkpandawarrior.threatwatch.core.data.NewsRepositoryImpl
import io.github.darkpandawarrior.threatwatch.core.database.ThreatWatchDatabase
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.network.FailureMode
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.MainDispatcherRule
import io.github.darkpandawarrior.threatwatch.core.testing.card
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ServerFireAttackTest {
    @get:Rule val main = MainDispatcherRule(UnconfinedTestDispatcher())

    private val backend = SettingsBackend()
    private val stories = listOf(card("a"), card("b"), card("c"))

    private fun attack(news: NewsRepository) = ServerFireAttack(news, backend, fire = 300.milliseconds, step = 100.milliseconds)

    @Test
    fun `a fire that never reaches the app is not tested, and the faults are off afterwards`() =
        runBlocking {
            val news = FakeNewsRepository().apply { feedStories = { stories } }

            val run = attack(news).play()

            assertEquals(AttackOutcome.NotTested, run.verdict.outcome, run.verdict.toString())
            assertEquals("3 of 3", run.facts.first())
            assertEquals(FailureMode.None, backend.config.value.failureMode)
        }

    @Test
    fun `the shipping repository over Room keeps the list through a real fire`() {
        val db =
            Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), ThreatWatchDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        LiveServer().use { server ->
            val news = NewsRepositoryImpl(server.api, NoOpErrorReporter, db.feedDao(), db.storyDetailDao(), Clock.systemUTC(), SecretBox.Plain, Dispatchers.Unconfined)
            val attack = ServerFireAttack(news, server.backend, fire = 900.milliseconds, step = 300.milliseconds)

            val run = runBlocking { attack.play() }

            assertEquals(AttackOutcome.Held, run.verdict.outcome, run.verdict.toString())
            assertTrue(run.card.bounced > 0)
        }
        db.close()
    }

    @Test
    fun `a list that empties when the server fails is reported as got through`() =
        runBlocking {
            val wiping =
                object : NewsRepository by FakeNewsRepository() {
                    override fun feed(
                        query: FeedQuery,
                        onTotal: ((Int) -> Unit)?,
                    ): Flow<PagingData<StoryCard>> =
                        backend.config
                            .map { it.failureMode == FailureMode.None }
                            .distinctUntilChanged()
                            .map { healthy -> PagingData.from(if (healthy) stories else emptyList()) }
                }

            val run = attack(wiping).play()

            assertEquals(AttackOutcome.GotThrough, run.verdict.outcome, run.verdict.toString())
            assertEquals("0 of 3", run.facts.first())
        }
}
