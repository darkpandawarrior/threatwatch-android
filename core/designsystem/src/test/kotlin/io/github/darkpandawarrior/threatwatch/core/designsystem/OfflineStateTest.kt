package io.github.darkpandawarrior.threatwatch.core.designsystem

import io.github.darkpandawarrior.threatwatch.core.designsystem.state.isOffline
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OfflineStateTest {
    @Test
    fun `only a missing connection is the offline screen, a slow server is an error with its own message`() {
        assertTrue(DataError.Network.NoConnection.isOffline())
        assertFalse(DataError.Network.Timeout.isOffline())
        assertFalse(DataError.Network.Server(503).isOffline())
    }
}
