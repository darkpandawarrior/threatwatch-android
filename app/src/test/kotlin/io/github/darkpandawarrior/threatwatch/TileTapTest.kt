package io.github.darkpandawarrior.threatwatch

import android.app.Application
import io.github.darkpandawarrior.threatwatch.core.data.tile.SubscriptionsTile
import io.github.darkpandawarrior.threatwatch.core.data.tile.SubscriptionsTileService
import io.github.darkpandawarrior.threatwatch.launch.LaunchLinks
import io.github.darkpandawarrior.threatwatch.launch.LaunchTarget
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowTileService
import kotlin.test.assertEquals

/** API 30: the tile still starts activities with a plain Intent, which Robolectric can read back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class)
class TileTapTest {
    @Test
    fun `the tile's link is the subscriptions launch link`() {
        assertEquals(LaunchLinks.uri(LaunchTarget.Subscriptions), SubscriptionsTile.LINK)
    }

    @Test
    fun `a tap opens the subscriptions screen, unlocking first if it has to`() {
        for (locked in listOf(false, true)) {
            val service = Robolectric.buildService(SubscriptionsTileService::class.java).get()
            Shadow.extract<ShadowTileService>(service).setLocked(locked)
            service.onClick()
            val started = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
            assertEquals(MainActivity::class.java.name, started.component?.className, "locked=$locked")
            assertEquals(LaunchTarget.Subscriptions, LaunchLinks.from(started), "locked=$locked")
        }
    }
}
