package io.github.darkpandawarrior.threatwatch.core.designsystem.permission

import io.github.darkpandawarrior.threatwatch.core.designsystem.permission.NotificationPermissionState.CanAsk
import io.github.darkpandawarrior.threatwatch.core.designsystem.permission.NotificationPermissionState.Granted
import io.github.darkpandawarrior.threatwatch.core.designsystem.permission.NotificationPermissionState.PermanentlyDenied
import io.github.darkpandawarrior.threatwatch.core.designsystem.permission.NotificationPermissionState.ShowRationale
import kotlin.test.Test
import kotlin.test.assertEquals

class NotificationPermissionStateTest {
    private fun state(
        sdk: Int = 35,
        granted: Boolean = false,
        rationale: Boolean = false,
        requested: Boolean = false,
        enabled: Boolean = true,
        channelBlocked: Boolean = false,
    ) = notificationPermissionState(sdk, granted, rationale, requested, enabled, channelBlocked)

    @Test
    fun `first launch on 13 and up can ask`() = assertEquals(CanAsk, state())

    @Test
    fun `granted and deliverable is granted`() = assertEquals(Granted, state(granted = true))

    @Test
    fun `denied once with a rationale on offer explains first`() = assertEquals(ShowRationale, state(requested = true, rationale = true))

    @Test
    fun `denied, asked before, no rationale is a permanent denial`() = assertEquals(PermanentlyDenied, state(requested = true))

    @Test
    fun `no rationale and never asked is still just a first ask`() = assertEquals(CanAsk, state(requested = false, rationale = false))

    @Test
    fun `granted but the app switch is off needs settings`() = assertEquals(PermanentlyDenied, state(granted = true, enabled = false))

    @Test
    fun `granted but only the alerts channel is silenced needs settings`() = assertEquals(PermanentlyDenied, state(granted = true, channelBlocked = true))

    @Test
    fun `below 13 there is no permission, only the switch and the channel`() {
        assertEquals(Granted, state(sdk = 32))
        assertEquals(Granted, state(sdk = 32, requested = true, rationale = true))
        assertEquals(PermanentlyDenied, state(sdk = 32, enabled = false))
        assertEquals(PermanentlyDenied, state(sdk = 32, channelBlocked = true))
    }

    @Test
    fun `a rationale never overrides a granted permission`() = assertEquals(Granted, state(granted = true, rationale = true))
}
