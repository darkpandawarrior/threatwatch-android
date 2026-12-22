package io.github.darkpandawarrior.threatwatch.feature.debug

import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.darkpandawarrior.threatwatch.core.data.device.PushTokenState
import io.github.darkpandawarrior.threatwatch.core.network.BackendConfig
import io.github.darkpandawarrior.threatwatch.core.network.LoggedRequest
import io.github.darkpandawarrior.threatwatch.core.network.RequestLog
import io.github.darkpandawarrior.threatwatch.core.network.SeededPush
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.ZoneId

/** The four pages of the console. Time is held still, so the dial and the countdown do not move between runs. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class DebugScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val log =
        RequestLog(keepDetail = true).apply {
            record(LoggedRequest(1, "GET", "https://fake.local/api/v1/cyber-news?limit=20", 200, 312, null))
            record(LoggedRequest(2, "GET", "https://fake.local/api/v1/news-subscriptions", 401, 45, null))
            record(LoggedRequest(3, "POST", "https://fake.local/api/v1/notification-devices", null, 10_000, "SocketTimeoutException"))
        }

    @Test
    fun `the four pages`() {
        val seed = SeededPush("8127922c-a1f5-47c1-ac3e-9886058a9dce", "0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10", "Incident alert", "Three new", 3)
        val state =
            DebugUiState(true, BackendConfig(), true, PushTokenState("sample-fcm-token", "sample-fcm-token", "dev-1"), "install-1", true, true, seed)
        val actions = DebugActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, { 200 })
        val passed = StressState.Done(StressReport(seed = 4711, steps = 200, errors = 31, problems = emptyList()))
        val host =
            rule.setScreen {
                DebugScreen(state, actions, null, {}, log, {}, false, now = { Instant.parse("2026-12-22T10:00:00Z") }, zone = ZoneId.of("Asia/Kolkata"), stress = passed)
            }
        listOf("Tools" to "debug_tools", "Requests" to "debug_requests", "Motion" to "debug_motion", "Sketches" to "debug_sketches").forEach { (page, name) ->
            if (page != "Tools") rule.onNodeWithText(page).performClick()
            rule.waitForIdle()
            rule.captureVariants(host, name)
        }
        rule.onNodeWithText("Tools").performClick()
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Passed.", substring = true))
        rule.waitForIdle()
        rule.captureVariants(host, "debug_scale")
    }
}
