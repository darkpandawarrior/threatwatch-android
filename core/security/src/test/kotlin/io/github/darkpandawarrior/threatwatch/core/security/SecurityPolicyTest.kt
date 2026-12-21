package io.github.darkpandawarrior.threatwatch.core.security

import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SecurityPolicyTest {
    private val policy = DefaultSecurityPolicy()

    @Test
    fun `tlp to secure window mapping`() {
        val expected =
            mapOf(
                Tlp.Clear to false,
                Tlp.Green to false,
                Tlp.Amber to true,
                Tlp.AmberStrict to true,
                Tlp.Red to true,
                Tlp.Unknown to true, // fail closed
            )
        assertEquals(Tlp.entries.toSet(), expected.keys, "a new Tlp value must be decided here")
        expected.forEach { (tlp, secure) -> assertEquals(secure, policy.requiresSecureWindow(tlp), tlp.name) }
        assertTrue(policy.requiresSecureWindow(null), "not yet known fails closed")
    }

    @Test
    fun `the master switch defaults on and can be flipped`() {
        assertTrue(policy.screenProtectionEnabled.value)
        policy.setScreenProtectionEnabled(false)
        assertFalse(policy.screenProtectionEnabled.value)
    }
}
