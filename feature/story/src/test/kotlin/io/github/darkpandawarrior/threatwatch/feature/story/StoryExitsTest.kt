package io.github.darkpandawarrior.threatwatch.feature.story

import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import io.github.darkpandawarrior.threatwatch.core.security.DefaultSecurityPolicy
import io.github.darkpandawarrior.threatwatch.core.security.StoryExit
import io.github.darkpandawarrior.threatwatch.core.testing.story
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** What the attack lab is told about each way out of a story. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StoryExitsTest {
    private val policy = DefaultSecurityPolicy()

    private fun open(exit: StoryExit) = Tlp.entries.filter { exit.lets(story().copy(tlp = it)) != null }

    @Test
    fun `Share offers CLEAR to AMBER+STRICT, Listen only CLEAR and GREEN, and neither RED nor unknown`() {
        assertEquals(listOf(Tlp.Clear, Tlp.Green, Tlp.Amber, Tlp.AmberStrict), open(ShareExit()))
        assertEquals(listOf(Tlp.Clear, Tlp.Green), open(ListenExit()))
    }

    @Test
    fun `the screen can be captured for CLEAR and GREEN, and for anything once protection is off`() {
        assertEquals(listOf(Tlp.Clear, Tlp.Green), open(CaptureExit(policy)))

        policy.setScreenProtectionEnabled(false)

        assertEquals(Tlp.entries.toList(), open(CaptureExit(policy)))
    }
}
