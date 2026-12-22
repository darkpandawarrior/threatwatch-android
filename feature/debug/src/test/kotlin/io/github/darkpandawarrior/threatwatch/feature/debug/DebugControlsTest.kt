package io.github.darkpandawarrior.threatwatch.feature.debug

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import io.github.darkpandawarrior.threatwatch.core.data.device.PushTokenState
import io.github.darkpandawarrior.threatwatch.core.designsystem.testing.TestTheme
import io.github.darkpandawarrior.threatwatch.core.network.BackendConfig
import io.github.darkpandawarrior.threatwatch.core.network.LoggedRequest
import io.github.darkpandawarrior.threatwatch.core.network.RequestLog
import io.github.darkpandawarrior.threatwatch.core.network.SeededPush
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import kotlin.test.assertTrue
import java.time.Instant
import java.time.ZoneId
import kotlin.test.assertEquals

/** Every control of the console, pressed once on the real screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class DebugControlsTest {
    @get:Rule val rule = createComposeRule()

    private val pressed = mutableListOf<String>()
    private var cleared = 0

    private val actions =
        DebugActions(
            setLatency = { pressed += "latency $it" },
            setFailureMode = { pressed += "mode $it" },
            setFailureScope = { pressed += "scope $it" },
            expireToken = { pressed += "expire" },
            publishStory = { pressed += "publish" },
            signIn = { pressed += "sign in" },
            signOut = { pressed += "sign out" },
            fireSeededPush = { pressed += "push" },
            recordNonFatal = { pressed += "non fatal" },
            forceCrash = { pressed += "crash" },
            setScreenProtection = { pressed += "protection $it" },
            applyPreset = { pressed += "preset $it" },
            fireExpiredWindowPush = { pressed += "expired push" },
            sendPush = { pressed += "send" },
            lastStatus = { null },
            setDataSize = { stories, subscriptions -> pressed += "size $stories/$subscriptions" },
            runStress = { pressed += "stress $it" },
        )

    private fun screen(log: RequestLog = RequestLog(keepDetail = true)) {
        val seed = SeededPush("8127922c-a1f5-47c1-ac3e-9886058a9dce", "0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10", "Ransomware", "Three new", 3)
        val state = DebugUiState(true, BackendConfig(), true, PushTokenState("tok", "tok", "dev-1"), "install-1", true, true, seed)
        rule.setContent {
            TestTheme {
                DebugScreen(state, actions, null, {}, log, { cleared++ }, false, now = { Instant.parse("2026-12-22T10:00:00Z") }, zone = ZoneId.of("Asia/Kolkata"))
            }
        }
    }

    @Test
    fun `the page switcher covers nothing of the page`() {
        screen()
        val page = rule.onNode(hasScrollToNodeAction()).getUnclippedBoundsInRoot()
        val switcher = rule.onNodeWithText("Sketches").getUnclippedBoundsInRoot()
        assertTrue(page.bottom <= switcher.top, "the page ($page) runs under the switcher ($switcher)")
    }

    /** By the click action, so a row is pressed wherever the scroll left it. */
    private fun press(text: String) {
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
        rule.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)
    }

    @Test
    fun `every control of the tools page reaches its action`() {
        screen()
        press("Publish a new story now")
        rule.onNodeWithContentDescription("Latency: 300 ms").performSemanticsAction(SemanticsActions.SetProgress) { it(1_200f) }
        // "500" is also a data size, so the failure modes are told apart by their neighbour.
        press("401")
        rule.onNode(hasText("500") and hasAnySibling(hasText("401"))).performSemanticsAction(SemanticsActions.OnClick)
        press("Timeout")
        press("Every request")
        press("Expire token now")
        press("10,000")
        press("50")
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Seed (empty for a new one)"))
        rule.onNode(hasText("Stress run") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        press("Sign out")
        press("Fire seeded push locally")
        press("Fire push for an expired window")
        press("Send push")
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Block screenshots of restricted stories"))
        rule.onNode(isToggleable() and hasAnySibling(hasText("Block screenshots of restricted stories"))).performSemanticsAction(SemanticsActions.OnClick)
        press("Record test non-fatal")
        press("Force crash")
        rule.onNodeWithText("Crash").performClick()

        assertEquals(
            listOf(
                "publish",
                "latency 1200",
                "mode Unauthorized",
                "mode ServerError",
                "mode Timeout",
                "scope Always",
                "expire",
                "size 10000/3",
                "size 80/50",
                "stress null",
                "sign out",
                "push",
                "expired push",
                "send",
                "protection false",
                "non fatal",
                "crash",
            ),
            pressed,
        )
    }

    @Test
    fun `the request log opens a row, copies it and clears`() {
        val log = RequestLog(keepDetail = true).apply { record(LoggedRequest(1, "GET", "https://fake.local/api/v1/cyber-news", 200, 12, null)) }
        screen(log)
        rule.onNodeWithText("Requests").performClick()
        rule.onNodeWithText("api/v1/cyber-news").performClick()
        rule.onNodeWithText("Copy as cURL").performClick()
        rule.onNodeWithText("Clear").performClick()
        assertEquals(1, cleared)
    }

    @Test
    fun `the motion page shows the parts the screens are built from, and its buttons work`() {
        screen()
        rule.onNodeWithText("Motion").performClick()
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription("Sample dial with 6 stories"))
        press("Add a story")
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription("Sample dial with 7 stories"))
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription("Sample radar with three names"))
        press("Change")
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription("Sample countdown of 90 minutes"))
        press("Check now")
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Guard on patrol and asleep"))
        press("Replay")
        press("Toggle")
    }
}
