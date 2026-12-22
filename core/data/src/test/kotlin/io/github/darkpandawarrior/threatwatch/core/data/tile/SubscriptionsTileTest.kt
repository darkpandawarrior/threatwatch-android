package io.github.darkpandawarrior.threatwatch.core.data.tile

import android.app.StatusBarManager
import android.os.Looper
import android.service.quicksettings.Tile
import io.github.darkpandawarrior.threatwatch.core.data.FakeThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.data.subscription.RecordingSink
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.dto.PageDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.SubscriptionDto
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowTileService
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import kotlin.test.assertEquals

private const val AT = "2026-10-23T13:00:00Z"

private class ListApi(
    var pages: List<List<Boolean>> = listOf(listOf(false, true, false)),
    var failure: Exception? = null,
) : ThreatWatchApi by FakeThreatWatchApi() {
    val offsets = mutableListOf<Int>()

    override suspend fun getSubscriptions(
        limit: Int?,
        offset: Int?,
    ): PageDto<SubscriptionDto> {
        offsets += offset ?: 0
        failure?.let { throw it }
        val index = offsets.size - 1
        val items =
            pages[index].mapIndexed { i, paused ->
                SubscriptionDto(id = "$index-$i", name = "n", cadence = "hourly", isPaused = paused, createdAt = AT, updatedAt = AT)
            }
        return PageDto(
            count = items.size,
            page = index + 1,
            size = items.size,
            totalPages = pages.size,
            limit = 50,
            offset = offset ?: 0,
            hasNext = index != pages.lastIndex,
            hasPrevious = index != 0,
            items = items,
        )
    }
}

/** The tile without its Hilt graph: the service is built but never created, and its counter is set by hand. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SubscriptionsTileTest {
    private val api = ListApi()

    private fun service(locked: Boolean = false): SubscriptionsTileService {
        val service = Robolectric.buildService(SubscriptionsTileService::class.java).get()
        service.subscriptions = ActiveSubscriptions(api, RecordingSink())
        Shadow.extract<ShadowTileService>(service).setLocked(locked)
        return service
    }

    private fun listen(service: SubscriptionsTileService): Tile {
        service.onStartListening()
        shadowOf(Looper.getMainLooper()).idle()
        return service.qsTile
    }

    @Test
    fun `counts the unpaused subscriptions across every page`() {
        api.pages = listOf(listOf(false, true), listOf(false, false))
        val tile = listen(service())
        assertEquals("3 active", tile.subtitle)
        assertEquals(Tile.STATE_ACTIVE, tile.state)
        assertEquals("Subscriptions", tile.label)
        assertEquals("Subscriptions, 3 active", tile.contentDescription)
        assertEquals(listOf(0, 2), api.offsets)
    }

    @Test
    fun `a list that cannot be read to the end is not counted`() {
        // More is promised but nothing comes.
        api.pages = listOf(emptyList(), listOf(false))
        assertEquals("Open to check", listen(service()).subtitle)
    }

    @Test
    fun `all paused is inactive`() {
        api.pages = listOf(listOf(true, true))
        val tile = listen(service())
        assertEquals("None active", tile.subtitle)
        assertEquals(Tile.STATE_INACTIVE, tile.state)
    }

    @Test
    fun `over the lock screen it asks for nothing and shows no count`() {
        val tile = listen(service(locked = true))
        assertEquals("Unlock to see", tile.subtitle)
        assertEquals(Tile.STATE_INACTIVE, tile.state)
        assertEquals(emptyList(), api.offsets)
    }

    @Test
    fun `a failed count says so, and a rejected session says signed out`() {
        api.failure = IOException("offline")
        assertEquals("Open to check", listen(service()).subtitle)
        api.failure = HttpException(Response.error<Any>(401, okhttp3.ResponseBody.create(null, "")))
        assertEquals("Signed out", listen(service()).subtitle)
    }

    @Test
    @Config(sdk = [26])
    fun `before subtitles the label carries the count`() {
        val tile = listen(service())
        assertEquals("Alerts: 2 active", tile.label)
        assertEquals("Subscriptions, 2 active", tile.contentDescription)
    }

    @Test
    fun `every answer to the add request maps to one outcome`() {
        assertEquals(AddTileResult.Added, SubscriptionsTile.resultOf(StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED))
        assertEquals(AddTileResult.AlreadyAdded, SubscriptionsTile.resultOf(StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED))
        assertEquals(AddTileResult.NotAdded, SubscriptionsTile.resultOf(StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED))
        assertEquals(AddTileResult.Failed, SubscriptionsTile.resultOf(StatusBarManager.TILE_ADD_REQUEST_ERROR_APP_NOT_IN_FOREGROUND))
    }
}
