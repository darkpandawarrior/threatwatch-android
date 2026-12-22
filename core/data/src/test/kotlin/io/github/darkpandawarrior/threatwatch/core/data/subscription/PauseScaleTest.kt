package io.github.darkpandawarrior.threatwatch.core.data.subscription

import io.github.darkpandawarrior.threatwatch.core.data.FakeThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.dto.PageDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.SubscriptionDto
import io.github.darkpandawarrior.threatwatch.core.testing.scaleResult
import io.github.darkpandawarrior.threatwatch.core.testing.scaleSeed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.time.Instant
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.measureTime

/**
 * 1,000 taps on pause switches while requests fail, replies are lost and the process is restarted, all drawn
 * from one seed and run on virtual time, so a seed replays exactly. The pause coordinator, the repository,
 * the cache and the error mapping are the app's; only the server is in memory. Every 25 taps, and at the end,
 * the requests in flight are left to land, the list is read once as a pull to refresh would, and every switch
 * must show what the server holds.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PauseScaleTest {
    @Test
    fun `1,000 taps with faults and restarts end with the screen equal to the server`() =
        runTest {
            val seed = scaleSeed("pause", 2002)
            val took = measureTime { run(seed) }
            scaleResult("pause", "wall=$took")
        }

    private class Server(
        private val random: Random,
        private val test: TestScope,
    ) : ThreatWatchApi by FakeThreatWatchApi() {
        /** The network and the server outlive a restart of the app. */
        val world = CoroutineScope(StandardTestDispatcher(test.testScheduler) + SupervisorJob())
        val paused = linkedMapOf<String, Boolean>().apply { repeat(SUBSCRIPTIONS) { put("sub-$it", false) } }
        private val updatedAt = paused.keys.associateWithTo(mutableMapOf()) { at(0) }
        var faults = true
        var writes = 0
        var rejectedWrites = 0
        var lostReplies = 0

        private fun at(millis: Long) = Instant.parse("2026-12-22T10:00:00Z").plusMillis(millis).toString()

        private fun dto(id: String) =
            SubscriptionDto(
                id = id,
                name = "Watch $id",
                cadence = "daily",
                cadenceTime = "09:00:00",
                isPaused = paused.getValue(id),
                createdAt = at(0),
                updatedAt = updatedAt.getValue(id),
            )

        private fun fault(): Fault {
            if (!faults) return Fault.None
            val roll = random.nextInt(100)
            return when {
                roll < 68 -> Fault.None
                roll < 75 -> Fault.ServerError
                roll < 82 -> Fault.Offline
                roll < 86 -> Fault.Rejected
                roll < 92 -> Fault.ReplyLost
                roll < 96 -> Fault.Timeout
                else -> Fault.AppliedLate
            }
        }

        private fun refuse(code: Int) = HttpException(Response.error<Unit>(code, """{"detail":"no"}""".toResponseBody()))

        override suspend fun patchSubscription(
            id: String,
            body: JsonObject,
        ): SubscriptionDto {
            val fault = fault()
            val there = random.nextLong(1, 400)
            val back = random.nextLong(1, 400)
            if (fault == Fault.Offline) {
                delay(there)
                throw IOException("never sent")
            }
            val wanted = body.getValue("is_paused").jsonPrimitive.boolean
            var reply: SubscriptionDto? = null
            // The worst case: the app gives up first and the write lands afterwards.
            val late = if (fault == Fault.AppliedLate) random.nextLong(500, 2_000) else 0
            // The server acts on what reached it, whether or not the app is still there to hear back.
            val server =
                world.launch {
                    delay(there + late)
                    if (fault == Fault.ServerError || fault == Fault.Rejected) return@launch
                    writes++
                    paused[id] = wanted
                    updatedAt[id] = at(test.testScheduler.currentTime)
                    reply = dto(id)
                }
            if (fault == Fault.AppliedLate) {
                delay(there)
                lostReplies++
                throw SocketTimeoutException("no reply yet")
            }
            server.join()
            delay(back)
            return when (fault) {
                Fault.ServerError -> throw refuse(500)
                Fault.Rejected -> {
                    rejectedWrites++
                    throw refuse(422)
                }
                Fault.ReplyLost -> {
                    lostReplies++
                    throw IOException("reply lost")
                }
                Fault.Timeout -> {
                    lostReplies++
                    throw SocketTimeoutException("no reply")
                }
                else -> checkNotNull(reply)
            }
        }

        override suspend fun getSubscriptions(
            limit: Int?,
            offset: Int?,
        ): PageDto<SubscriptionDto> {
            val fault = fault()
            delay(random.nextLong(1, 400))
            if (fault != Fault.None) throw IOException("list failed")
            val from = offset ?: 0
            val page = paused.keys.drop(from).take(limit ?: 20).map(::dto)
            return PageDto(paused.size, 1, page.size, 1, limit ?: 20, from, hasNext = from + page.size < paused.size, hasPrevious = from > 0, items = page)
        }
    }

    private enum class Fault { None, ServerError, Offline, Rejected, ReplyLost, Timeout, AppliedLate }

    /** One life of the app's process. */
    private class App(
        server: Server,
        test: TestScope,
    ) {
        val scope = CoroutineScope(StandardTestDispatcher(test.testScheduler) + SupervisorJob())
        val cache = SubscriptionCache()
        val repository = SubscriptionRepositoryImpl(server, cache, RecordingSink(), scope)
        val pause = PauseCoordinator(repository, cache, scope)

        /** What the switch draws: the last tap, else the copy the list was loaded with. */
        fun shown(id: String): Boolean? = pause.states.value[id]?.desired ?: cache[id]?.isPaused

        /** Reading one subscription walks the list, which fills the cache with every row of the page. */
        fun refresh(id: String) = scope.launch { repository.read(id) }
    }

    private fun TestScope.run(seed: Long) {
        val random = Random(seed)
        val server = Server(Random(seed + 1), this)
        val ids = server.paused.keys.toList()
        var app = App(server, this)
        var restarts = 0
        var refreshes = 0
        var taps = 0
        var checkpoints = 0
        var wrongBeforeRefresh = 0

        fun load() {
            while (app.cache.state.value.size < ids.size) {
                app.refresh(ids.last())
                advanceUntilIdle()
            }
        }
        /** Let everything land, pull to refresh with nothing failing, and compare every switch with the server. */
        fun checkpoint() {
            advanceUntilIdle()
            val states = app.pause.states.value
            assertTrue(states.values.none { it.syncing }, "seed $seed: a switch never settled: $states")
            // Not asserted: a write that landed after the app stopped waiting cannot be known until a read.
            wrongBeforeRefresh += ids.count { app.shown(it) != server.paused.getValue(it) }
            server.faults = false
            app.refresh(ids.first())
            advanceUntilIdle()
            server.faults = true
            assertEquals(server.paused.toMap(), ids.associateWith { checkNotNull(app.shown(it)) }, "seed $seed, tap $taps: screen against server")
            checkpoints++
        }
        load()
        while (taps < TAPS) {
            advanceTimeBy(random.nextLong(0, 500))
            runCurrent()
            when (random.nextInt(100)) {
                in 0..1 -> {
                    app.scope.cancel()
                    app = App(server, this)
                    restarts++
                    load()
                }
                in 2..6 -> {
                    app.refresh(ids.random(random))
                    refreshes++
                }
                else -> {
                    val id = ids.random(random)
                    app.pause.setPaused(id, !checkNotNull(app.shown(id)))
                    taps++
                    if (taps % CHECK_EVERY == 0) checkpoint()
                }
            }
        }
        app.scope.cancel()
        server.world.cancel()
        scaleResult(
            "pause",
            "taps=$taps subscriptions=${ids.size} restarts=$restarts refreshes=$refreshes writesApplied=${server.writes} " +
                "rejected=${server.rejectedWrites} repliesLost=${server.lostReplies} checkpoints=$checkpoints wrongBeforeRefresh=$wrongBeforeRefresh " +
                "wrongAfterRefresh=0 virtualSeconds=${testScheduler.currentTime / 1000}",
        )
    }

    private companion object {
        const val TAPS = 1_000
        const val SUBSCRIPTIONS = 8
        const val CHECK_EVERY = 25
    }
}
