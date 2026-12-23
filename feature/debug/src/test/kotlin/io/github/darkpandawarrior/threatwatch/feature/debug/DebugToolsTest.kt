package io.github.darkpandawarrior.threatwatch.feature.debug

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import io.github.darkpandawarrior.threatwatch.core.data.device.PushTokenState
import io.github.darkpandawarrior.threatwatch.core.designsystem.ThreatWatchTheme
import io.github.darkpandawarrior.threatwatch.core.network.BackendConfig
import io.github.darkpandawarrior.threatwatch.core.network.LoggedRequest
import io.github.darkpandawarrior.threatwatch.core.network.RequestLog
import io.github.darkpandawarrior.threatwatch.core.network.RequestLogFormat
import io.github.darkpandawarrior.threatwatch.core.network.SeededPush
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DebugToolsTest {
    @get:Rule val rule = createComposeRule()

    private val context get() = RuntimeEnvironment.getApplication()
    private val seed = SeededPush("8127922c-a1f5-47c1-ac3e-9886058a9dce", "0d6b5c0e-9d57-4c8a-bd5a-6f3a7a3f2b10", "Ransomware", "Three new", 3)
    private val presets = mutableListOf<ScenarioPreset>()
    private val sent = mutableListOf<PushDraft>()
    private var expiredPushes = 0

    private fun actions() =
        DebugActions(
            setLatency = {},
            setFailureMode = {},
            setFailureScope = {},
            expireToken = {},
            publishStory = {},
            signIn = {},
            signOut = {},
            fireSeededPush = {},
            recordNonFatal = {},
            forceCrash = {},
            setScreenProtection = {},
            applyPreset = { presets += it },
            fireExpiredWindowPush = { expiredPushes++ },
            sendPush = { sent += it },
            lastStatus = { 503 },
        )

    private fun tools(push: PushTokenState = PushTokenState("secret-fcm-token", "secret-fcm-token", "dev-1")) {
        val state =
            DebugUiState(
                isFake = true,
                config = BackendConfig(),
                signedIn = true,
                push = push,
                installId = "install-1",
                screenProtection = true,
                canFireSeededPush = true,
                seededPush = seed,
            )
        rule.setContent { ThreatWatchTheme { ToolsSection(state, actions(), false, PaddingValues()) } }
    }

    private fun scrollTo(text: String) = rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))

    @Test
    fun `scenario chips and the expired window button reach their actions`() {
        tools()
        rule.onNodeWithText("Normal").assertIsSelected()
        rule.onNodeWithText("Server errors").performClick()
        rule.onNodeWithText("Expire token").performClick()
        assertEquals(listOf(ScenarioPreset.ServerErrors, ScenarioPreset.ExpiredToken), presets)
        scrollTo("Fire push for an expired window")
        rule.onNodeWithText("Fire push for an expired window").performClick()
        assertEquals(1, expiredPushes)
    }

    @Test
    fun `the composer starts from the seeded ids and refuses a bad one`() {
        tools()
        scrollTo("Send push")
        rule.onNodeWithText("Send push").assertIsEnabled().performClick()
        assertEquals(PushDraft(seed.subscriptionId, seed.windowId), sent.single())
        rule.onNode(hasSetTextAction() and hasText(seed.windowId)).performTextReplacement("nope")
        rule.onNodeWithText("Needs a UUID").assertExists()
        rule.onNodeWithText("Send push").assertIsNotEnabled()
    }

    @Test
    fun `the push token and device id are shown, and each copy button copies the whole value`() {
        val token = "c7Kq2mXnTfa:APA91bHPRgkF3xTzq8vWm5nYd2LsQe7JcUo4iA0ZbN9t"
        val deviceId = "5b1c9a52-4f0e-4b7e-9a55-2d3c1f8e6a10"
        tools(PushTokenState(token, token, deviceId))
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        for ((label, value) in listOf("FCM token" to token, "Device id" to deviceId)) {
            scrollTo(label)
            // The row shows the ends of a long value.
            rule.onNodeWithText(value.take(8) + "..." + value.takeLast(6)).assertExists()
            rule.onNodeWithContentDescription("Copy $label").performClick()
            rule.waitForIdle()
            assertEquals(value, clipboard.primaryClip?.getItemAt(0)?.text?.toString(), label)
        }
    }

    @Test
    fun `diagnostics hold these lines and nothing else`() {
        tools()
        scrollTo("Copy diagnostics")
        rule.onNodeWithText("Copy diagnostics").performClick()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        rule.waitUntil { clipboard.primaryClip != null }
        val lines = clipboard.primaryClip!!.getItemAt(0).text.lines()
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        assertEquals(
            listOf(
                "ThreatWatch diagnostics",
                "app: $version (fake)",
                "android: API 35",
                "model: ${Build.MODEL}",
                "notifications: on",
                "alert channel: missing",
                "last HTTP status: 503",
            ),
            lines,
        )
    }

    private fun entry(
        id: Long,
        status: Int?,
        failure: String? = null,
    ) = LoggedRequest(
        id = id,
        method = "GET",
        url = "https://fake.local/api/v1/news-subscriptions/$id",
        status = status,
        durationMs = 12,
        failure = failure,
        headers = listOf("Authorization" to RequestLogFormat.header("Authorization", "Bearer very-secret-bearer")),
        responseBody = RequestLogFormat.body("""{"access_token":"very-secret-access"}"""),
    )

    @Test
    fun `export keeps newest first, stays redacted and stays under its cap`() {
        val text = exportText(listOf(entry(2, 200), entry(1, null, "SocketTimeoutException")))
        assertTrue(text.startsWith("200 in 12 ms"))
        assertTrue("SocketTimeoutException in 12 ms" in text)
        assertTrue("Bearer \$TOKEN" in text)
        assertFalse("very-secret" in text)

        val many = exportText(List(50) { entry(it.toLong(), 200) }, maxChars = 1_000)
        assertTrue(many.length < 1_100, "${many.length}")
        assertTrue(many.endsWith("older requests left out)"))
        assertTrue("/news-subscriptions/0\n" in many)
    }

    @Test
    fun `export names the request and never carries a story, a request body or a query`() {
        val story =
            entry(1, 200).copy(
                url = "https://fake.local/api/v1/news/k1?q=acme",
                headers = listOf("Accept" to "application/json"),
                requestBody = """{"name":"Watched actor"}""",
                responseBody = """{"tlp":"AMBER","title":"Restricted headline","summary":"Restricted summary"}""",
            )
        assertEquals("200 in 12 ms\nGET /api/v1/news/k1\nAccept: application/json", exportText(listOf(story)))
    }

    @Test
    fun `share sends the log as plain text through the chooser`() {
        val log = RequestLog(keepDetail = true).apply { record(entry(1, 200)) }
        rule.setContent { ThreatWatchTheme { RequestLogSection(log, {}, PaddingValues()) } }
        rule.onNodeWithText("Share").performClick()
        val chooser = shadowOf(context).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION")
        val send = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("text/plain", send.type)
        assertEquals(exportText(log.entries.value), send.getStringExtra(Intent.EXTRA_TEXT))
    }
}
