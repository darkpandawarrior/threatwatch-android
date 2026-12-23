package io.github.darkpandawarrior.threatwatch.core.data

import android.net.ConnectivityManager
import io.github.darkpandawarrior.threatwatch.core.security.SecretBox
import android.net.NetworkInfo
import io.github.darkpandawarrior.threatwatch.core.data.di.DataModule
import io.github.darkpandawarrior.threatwatch.core.database.FEED_KEY
import io.github.darkpandawarrior.threatwatch.core.database.ThreatWatchDatabase
import io.github.darkpandawarrior.threatwatch.core.domain.FeedCacheStatus
import io.github.darkpandawarrior.threatwatch.core.domain.FeedFreshness
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals

/** What the header is told about the saved feed, with the phone's network as the app sees it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SavedFeedStatusTest {
    private val context = RuntimeEnvironment.getApplication()
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val shadow = shadowOf(connectivity)
    private val connected: NetworkInfo? = connectivity.activeNetworkInfo
    private val network = connectivity.activeNetwork!!
    private val now = Instant.parse("2026-12-22T10:00:00Z")
    private val api = FakeThreatWatchApi((1..45).map { cardDto(it) })
    private lateinit var db: ThreatWatchDatabase
    private val scope = CoroutineScope(Job() + Dispatchers.Unconfined)

    @Before
    fun setUp() {
        db = inMemoryDatabase()
    }

    @After
    fun close() {
        scope.cancel()
        db.close()
    }

    /** A repository and its status as a new process would build them over the same database. */
    private fun process(): Pair<NewsRepositoryImpl, FeedCacheStatus> {
        val repo = NewsRepositoryImpl(api, RecordingErrorReporter(), db.feedDao(), db.storyDetailDao(), Clock.fixed(now, ZoneOffset.UTC), SecretBox.Plain, Dispatchers.Unconfined)
        return repo to DataModule.feedCacheStatus(repo, scope, context)
    }

    private fun goOffline() {
        shadow.setActiveNetworkInfo(null)
        shadow.networkCallbacks.toList().forEach { it.onLost(network) }
    }

    private fun comeBack() {
        shadow.setActiveNetworkInfo(connected)
        shadow.networkCallbacks.toList().forEach { it.onAvailable(network) }
    }

    private fun FeedCacheStatus.becomes(wanted: FeedFreshness) =
        runBlocking { assertEquals(wanted, runCatching { withTimeout(2_000) { freshness.first { it == wanted } } }.getOrElse { freshness.value }) }

    private val saved = FeedFreshness.Offline(Instant.parse("2026-12-22T10:00:00Z"))

    @Test
    fun `an offline start shows the saved copy and its time, without a request having failed`() = runBlocking {
        process().first.check()
        goOffline()

        // A new process: nothing has been asked of the server, and a copy this fresh asks nothing.
        process().second.becomes(saved)
    }

    @Test
    fun `going offline while open says saved, and coming back says what the requests say`() = runBlocking {
        val (repo, status) = process()
        repo.check()
        status.becomes(FeedFreshness.Live)

        goOffline()
        status.becomes(saved)

        comeBack()
        status.becomes(FeedFreshness.Live)
    }

    @Test
    fun `a copy saved while offline is told as saved`() = runBlocking {
        goOffline()
        val (repo, status) = process()
        status.becomes(FeedFreshness.Live)

        // The in-process and loopback servers answer with the phone's network off.
        repo.check()

        status.becomes(saved)
    }

    @Test
    fun `with nothing saved there is no saved copy to speak of`() = runBlocking {
        goOffline()
        api.failure = IOException("down")
        val (repo, status) = process()

        repo.check()

        status.becomes(FeedFreshness.Live)
        assertEquals(null, db.feedDao().remoteKeys(FEED_KEY))
    }
}
