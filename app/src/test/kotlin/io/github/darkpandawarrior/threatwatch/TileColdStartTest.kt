package io.github.darkpandawarrior.threatwatch

import android.os.Looper
import android.service.quicksettings.Tile
import io.github.darkpandawarrior.threatwatch.core.data.tile.SubscriptionsTileService
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The system binds the tile with no screen open: the real Hilt graph and the in-app backend have to be enough. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TileColdStartTest {
    @Test
    fun `a new process shows the count from the backend`() {
        val service = Robolectric.buildService(SubscriptionsTileService::class.java).create().get()
        service.onStartListening()
        // The backend answers on its own threads, after its usual latency and a first token refresh.
        val deadline = System.nanoTime() + 15_000_000_000L
        while (service.qsTile.subtitle == null && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
        }
        val subtitle = assertNotNull(service.qsTile.subtitle, "no answer in 15 s").toString()
        assertTrue(Regex("[1-9]\\d* active").matches(subtitle), subtitle)
        assertEquals(Tile.STATE_ACTIVE, service.qsTile.state)
    }
}
