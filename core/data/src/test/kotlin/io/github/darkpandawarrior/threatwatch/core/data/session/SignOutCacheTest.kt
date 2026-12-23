package io.github.darkpandawarrior.threatwatch.core.data.session

import androidx.paging.ExperimentalPagingApi
import kotlinx.coroutines.Dispatchers
import io.github.darkpandawarrior.threatwatch.core.security.SecretBox
import androidx.paging.LoadType
import androidx.paging.PagingConfig
import androidx.paging.PagingState
import androidx.paging.RemoteMediator.MediatorResult
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeVisitLog
import io.github.darkpandawarrior.threatwatch.core.testing.FakeAssistantAccess
import io.github.darkpandawarrior.threatwatch.core.data.FakeThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.data.NewsRepositoryImpl
import io.github.darkpandawarrior.threatwatch.core.data.RecordingErrorReporter
import io.github.darkpandawarrior.threatwatch.core.data.cardDto
import io.github.darkpandawarrior.threatwatch.core.data.device.FixedTokenSource
import io.github.darkpandawarrior.threatwatch.core.data.device.FlagStore
import io.github.darkpandawarrior.threatwatch.core.data.device.InMemoryPushTokenStore
import io.github.darkpandawarrior.threatwatch.core.data.device.PushTokenState
import io.github.darkpandawarrior.threatwatch.core.data.device.RegistrationLock
import io.github.darkpandawarrior.threatwatch.core.data.inMemoryDatabase
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertPoster
import io.github.darkpandawarrior.threatwatch.core.data.push.PushContent
import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionCache
import io.github.darkpandawarrior.threatwatch.core.data.subscription.appScope
import io.github.darkpandawarrior.threatwatch.core.database.FEED_KEY
import io.github.darkpandawarrior.threatwatch.core.database.StoryCardEntity
import io.github.darkpandawarrior.threatwatch.core.database.StoryDetailDao
import io.github.darkpandawarrior.threatwatch.core.database.ThreatWatchDatabase
import io.github.darkpandawarrior.threatwatch.core.domain.DeviceRepository
import io.github.darkpandawarrior.threatwatch.core.model.NotificationDevice
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import io.github.darkpandawarrior.threatwatch.core.network.dto.StoryDto
import java.time.Clock
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What sign-out leaves on the phone, with the real repository and database. */
@OptIn(ExperimentalPagingApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SignOutCacheTest {
    private lateinit var db: ThreatWatchDatabase
    private lateinit var repo: NewsRepositoryImpl
    private val api =
        FakeThreatWatchApi((1..45).map { cardDto(it) }).apply {
            story = StoryDto(activityKey = "story-1", title = "Victim list", sectionLabel = "Ransomware", publishedTs = "2026-12-20T10:00:00Z", tlp = "Red")
        }
    private val reporter = RecordingErrorReporter()
    private val subscriptions = SubscriptionCache()
    private val state = PagingState<Int, StoryCardEntity>(emptyList(), null, PagingConfig(pageSize = 20), 0)

    @Before
    fun setUp() {
        db = inMemoryDatabase()
        repo = NewsRepositoryImpl(api, reporter, db.feedDao(), db.storyDetailDao(), Clock.systemUTC(), SecretBox.Plain, Dispatchers.Unconfined)
    }

    @After
    fun close() = db.close()

    private suspend fun TestScope.signOut(news: NewsRepository = repo) {
        val devices =
            object : DeviceRepository {
                override suspend fun register(token: String): Outcome<NotificationDevice> = error("not used")

                override suspend fun revoke(endedSessionToken: String?) = Outcome.Success(Unit)
            }
        val alerts =
            object : AlertPoster {
                override fun post(content: PushContent) = true

                override fun clear() = Unit
            }
        val session = SessionManager(FixedTokenSource(), FlagStore(), appScope())
        SessionActions(devices, InMemoryPushTokenStore(PushTokenState("t")), session, alerts, RegistrationLock(), news, subscriptions, { briefsForgotten++ }, visits, assistant, appScope()).signOut()
    }

    private var briefsForgotten = 0
    private val visits = FakeVisitLog(Instant.EPOCH)
    private val assistant = FakeAssistantAccess(on = true)

    private suspend fun assertNothingSaved() {
        assertEquals(0, db.feedDao().count(), "feed rows")
        assertNull(db.feedDao().remoteKeys(FEED_KEY), "remote keys")
        assertNull(db.storyDetailDao().get("story-1"), "opened story")
    }

    @Test
    fun `sign-out forgets the last visit and the leave for the assistant, even when a delete throws`() =
        runTest {
            val broken =
                object : NewsRepository by repo {
                    override suspend fun clearCache() = error("disk full")
                }

            assertFailsWith<IllegalStateException> { signOut(broken) }

            assertEquals(1, briefsForgotten)
            assertNull(visits.last)
            assertEquals(false, assistant.enabled.value)
        }

    @Test
    fun `sign-out deletes the saved feed, its resume key and the opened stories`() =
        runTest {
            repo.check()
            repo.story("story-1")
            assertEquals(20, db.feedDao().count())

            signOut()

            assertEquals(1, briefsForgotten, "the remembered brief")
            assertNothingSaved()
            assertNull(repo.feedTotal.value)
            assertNull(repo.answeredAt.value)
        }

    @Test
    fun `a next page answered after sign-out is not saved`() =
        runTest {
            val mediator = repo.savedFeedMediator()
            mediator.load(LoadType.REFRESH, state)
            api.afterFeed = { signOut() }

            assertIs<MediatorResult.Error>(mediator.load(LoadType.APPEND, state))

            assertNothingSaved()
        }

    @Test
    fun `a refresh answered after sign-out is not saved`() =
        runTest {
            api.afterFeed = { signOut() }

            assertIs<MediatorResult.Error>(repo.savedFeedMediator().load(LoadType.REFRESH, state))

            assertNothingSaved()
        }

    @Test
    fun `a live check answered after sign-out saves nothing`() =
        runTest {
            api.afterFeed = { signOut() }

            repo.check()

            assertNothingSaved()
        }

    @Test
    fun `a widget fetch answered after sign-out saves nothing and hands the widget nothing`() =
        runTest {
            api.afterFeed = { signOut() }

            assertNull(repo.widgetHead(3))

            assertNothingSaved()
        }

    @Test
    fun `a story answered after sign-out is not saved`() =
        runTest {
            api.afterStory = { signOut() }

            repo.story("story-1")

            assertNothingSaved()
        }

    @Test
    fun `a delete that fails is reported and does not stop the other`() =
        runTest {
            val failing =
                object : StoryDetailDao by db.storyDetailDao() {
                    override suspend fun deleteAll() = throw IllegalStateException("database is closed")
                }
            val broken = NewsRepositoryImpl(api, reporter, db.feedDao(), failing, Clock.systemUTC(), SecretBox.Plain, Dispatchers.Unconfined)
            broken.check()

            signOut(broken)

            assertEquals(0, db.feedDao().count())
            assertEquals("cache-clear", reporter.recorded.single().second["endpoint"])
        }
}
