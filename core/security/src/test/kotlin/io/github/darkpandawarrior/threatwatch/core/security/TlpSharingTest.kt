package io.github.darkpandawarrior.threatwatch.core.security

import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import org.junit.Test
import kotlin.test.assertEquals

class TlpSharingTest {
    @Test
    fun `every marking and the loading state has its audience`() {
        assertEquals(
            mapOf(
                Tlp.Clear to TlpSharing.Open,
                Tlp.Green to TlpSharing.Open,
                Tlp.Amber to TlpSharing.OrganisationAndClients,
                Tlp.AmberStrict to TlpSharing.OrganisationOnly,
                Tlp.Red to TlpSharing.Blocked,
                Tlp.Unknown to TlpSharing.Blocked,
                null to TlpSharing.Blocked,
            ),
            (Tlp.entries + null).associateWith(::tlpSharing),
        )
    }
}
