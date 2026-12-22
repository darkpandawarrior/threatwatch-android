package io.github.darkpandawarrior.threatwatch.core.data

import androidx.paging.PagingDataEvent
import androidx.paging.PagingDataPresenter
import androidx.room.Room
import io.github.darkpandawarrior.threatwatch.core.database.ThreatWatchDatabase
import io.github.darkpandawarrior.threatwatch.core.domain.FeedQuery
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.network.BaseUrlInterceptor
import io.github.darkpandawarrior.threatwatch.core.network.FailureMode
import io.github.darkpandawarrior.threatwatch.core.network.FailureScope
import io.github.darkpandawarrior.threatwatch.core.network.NetworkFactory
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.auth.AuthInterceptor
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionFlagStore
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import io.github.darkpandawarrior.threatwatch.core.network.auth.TokenAuthenticator
import io.github.darkpandawarrior.threatwatch.core.networkfake.FakeBackend
import io.github.darkpandawarrior.threatwatch.core.testing.scaleResult
import io.github.darkpandawarrior.threatwatch.core.testing.scaleSeed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.newSingleThreadContext
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Clock
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.measureTime

/**
 * 10,000 stories on the fake server, read through the app's repository, remote mediator and a database file:
 * down to the 2,000th story with new stories published on the way, back to the top, a restart with no network,
 * and on to the end. Every window of the list is a run of the server's order with nothing twice and nothing
 * skipped, only a few pages are held in memory, and the database size is measured.
 */
@OptIn(ExperimentalCoroutinesApi::class, DelicateCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PagingScaleTest {
    private val main = newSingleThreadContext("main")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val backend = FakeBackend()
    private val app = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        Dispatchers.setMain(main)
        backend.update { it.copy(latencyMs = 0, storyCount = 10_000, tokenTtlSeconds = 3_600) }
    }

    @After
    fun close() {
        scope.cancel()
        backend.shutdown()
        Dispatchers.resetMain()
        main.close()
        app.deleteDatabase(DATABASE)
    }

    private fun api(): ThreatWatchApi {
        val session =
            SessionManager(
                backend,
                object : SessionFlagStore {
                    override val signedOut = flowOf(false)

                    override suspend fun setSignedOut(value: Boolean) = Unit
                },
                scope,
            )
        val client =
            NetworkFactory.okHttpClient(BaseUrlInterceptor(backend), AuthInterceptor(session), TokenAuthenticator(session), logToConsole = false)
        return NetworkFactory.api(client)
    }

    private fun repository(database: ThreatWatchDatabase) =
        NewsRepositoryImpl(api(), NoOpErrorReporter, database.feedDao(), database.storyDetailDao(), Clock.systemUTC())

    /** Every key the server holds, newest first, asked for as any client would. */
    private suspend fun serverOrder(): List<String> {
        val api = api()
        val keys = ArrayList<String>()
        do {
            val page = api.getFeed(limit = 50, offset = keys.size)
            keys += page.items.map { it.activityKey }
        } while (page.hasNext)
        return keys
    }

    private fun database() = Room.databaseBuilder(app, ThreatWatchDatabase::class.java, DATABASE).build()

    /** One open list: what `LazyColumn` over `LazyPagingItems` holds. */
    private inner class Screen(repository: NewsRepositoryImpl) {
        val presenter =
            object : PagingDataPresenter<StoryCard>(mainContext = main) {
                override suspend fun presentPagingDataEvent(event: PagingDataEvent<StoryCard>) = Unit
            }
        val job: Job = scope.launch(main) { repository.feed(FeedQuery()).collectLatest { presenter.collectFrom(it) } }
        var mostHeld = 0

        suspend fun keys(): List<String> =
            withContext(main) { presenter.snapshot().items.map { it.activityKey }.also { mostHeld = maxOf(mostHeld, it.size) } }

        /** Touches one end of the list, as scrolling to it does, and waits for the list to change. */
        suspend fun scroll(
            down: Boolean,
            from: List<String>,
            limitMs: Long = 20_000,
        ): List<String> =
            withTimeout(limitMs) {
                var now = from
                while (now == from || now.isEmpty()) {
                    withContext(main) { if (presenter.size > 0) presenter[if (down) presenter.size - 1 else 0] }
                    delay(1)
                    now = keys()
                }
                now
            }
    }

    @Test
    fun `2,000 stories down and back, a restart, and on to the end`() =
        runBlocking {
            val seed = scaleSeed("paging", 6006)
            val random = Random(seed)
            // The server's list as it was before anything new was published.
            val order = serverOrder()
            val place = order.withIndex().associate { (index, key) -> key to index }
            assertEquals(10_000, place.size)
            val everSeen = HashSet<String>()

            fun check(
                window: List<String>,
                step: String,
            ) {
                assertEquals(window.size, window.toSet().size, "seed $seed, $step: a key twice")
                val places = window.mapNotNull { place[it] }
                assertEquals(window.size, places.size, "seed $seed, $step: a story that was published later is in the middle of the list")
                assertTrue(
                    places.zipWithNext().all { (a, b) -> b == a + 1 },
                    "seed $seed, $step: stories skipped or out of order near ${places.firstOrNull()}",
                )
                everSeen += window
            }

            var published = 0
            var database = database()
            var screen = Screen(repository(database))
            var window = screen.scroll(down = true, from = emptyList())
            check(window, "first")
            var nextPublish = random.nextInt(100, 300)
            var jumps = 0
            val down =
                measureTime {
                    while (place.getValue(window.last()) < TARGET - 1) {
                        val edge = window.last()
                        window = screen.scroll(down = true, from = window)
                        // The row the reader is on must still be there, or the list has jumped under them.
                        if (edge !in window) jumps++
                        check(window, "down")
                        if (place.getValue(window.last()) > nextPublish) {
                            backend.publishNow()
                            published++
                            nextPublish += random.nextInt(100, 300)
                        }
                    }
                }
            assertEquals(0, jumps, "seed $seed: times the list jumped away from the row being read")
            val rowsAtTarget = database.feedDao().count()
            val bytesAtTarget = size()
            // Everything read so far is in the database, in the server's order, from the top without a hole.
            assertEquals(order.take(rowsAtTarget), database.feedDao().head(rowsAtTarget).map { it.activityKey }, "seed $seed: the saved list")
            assertEquals(emptyList(), (0 until TARGET).filter { order[it] !in everSeen }, "seed $seed: stories never on screen")

            var upSteps = 0
            val startedUpAt = place.getValue(window.first())
            val up =
                measureTime {
                    while (window.first() != order.first()) {
                        window = screen.scroll(down = false, from = window)
                        check(window, "up")
                        upSteps++
                    }
                }

            // A restart with no network: what was read is still there, and nothing is asked of the server to show it.
            screen.job.cancelAndJoin()
            database.close()
            backend.update { it.copy(failureMode = FailureMode.Offline, failureScope = FailureScope.Always) }
            database = database()
            screen = Screen(repository(database))
            window = screen.scroll(down = true, from = emptyList())
            check(window, "restart")
            assertEquals(order.first(), window.first(), "seed $seed: the restart starts at the top")
            while (place.getValue(window.last()) < rowsAtTarget / 2) {
                window = screen.scroll(down = true, from = window)
                check(window, "offline")
            }
            backend.update { it.copy(failureMode = FailureMode.None) }

            var rows = database.feedDao().count()
            val toEnd =
                measureTime {
                    // The server takes offsets up to 10,000, so the list ends there.
                    var stuck = 0
                    var steps = 0
                    var timedOut = 0
                    var mark = System.nanoTime()
                    while (stuck < 3) {
                        val last = window.last()
                        // A list that has ended stops changing.
                        window = runCatching { screen.scroll(down = true, from = window, limitMs = 2_000) }.getOrElse { timedOut++; window }
                        if (++steps % 50 == 0) {
                            println("SCALE paging steps=$steps at=${place.getValue(window.last())} timedOut=$timedOut ms=${(System.nanoTime() - mark) / 1_000_000}")
                            mark = System.nanoTime()
                        }
                        check(window, "to the end")
                        if (window.last() == last) stuck++ else stuck = 0
                        if (place.getValue(window.last()) >= 10_000 - 1 - published) break
                    }
                }
            rows = database.feedDao().count()
            val deepest = place.getValue(window.last()) + 1
            val bytes = size()
            screen.job.cancelAndJoin()
            database.close()

            assertTrue(screen.mostHeld <= MOST_HELD, "seed $seed: ${screen.mostHeld} stories held in memory")
            assertTrue(rows <= ROW_LIMIT, "seed $seed: $rows rows in the database")
            scaleResult(
                "paging",
                "served=10000 published=$published rowsAt2000=$rowsAtTarget kbAt2000=${bytesAtTarget / 1024} deepest=$deepest rows=$rows " +
                    "kb=${bytes / 1024} mostHeldInMemory=${screen.mostHeld} down=$down up=$up upFrom=$startedUpAt upSteps=$upSteps toEnd=$toEnd",
            )
        }

    /** The database and its write-ahead log. */
    private fun size(): Long =
        listOf("", "-wal").sumOf { app.getDatabasePath(DATABASE + it).length() }

    private companion object {
        const val DATABASE = "scale.db"
        const val TARGET = 2_000
        const val MOST_HELD = 200
        const val ROW_LIMIT = 10_100
    }
}
