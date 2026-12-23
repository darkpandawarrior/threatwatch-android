package io.github.darkpandawarrior.threatwatch

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import io.github.darkpandawarrior.threatwatch.core.designsystem.onboarding.OnboardingDestination
import io.github.darkpandawarrior.threatwatch.core.designsystem.permission.NotificationPermissionBanner
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** The system dialog answers "not granted" both for Deny and for closing it; only Deny turns the rationale on. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "w393dp-h852dp-mdpi")
class PermissionDismissTest {
    @get:Rule(order = -2) val drain = DrainFrames()

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var asked = 0
    private var recorded = 0

    /** Answers every request with "not granted", after doing what the choice does to the rationale. */
    private fun dialog(denies: Boolean) =
        object : ActivityResultRegistryOwner {
            override val activityResultRegistry =
                object : ActivityResultRegistry() {
                    override fun <I, O> onLaunch(
                        requestCode: Int,
                        contract: ActivityResultContract<I, O>,
                        input: I,
                        options: ActivityOptionsCompat?,
                    ) {
                        asked++
                        shadowOf(RuntimeEnvironment.getApplication().packageManager)
                            .setShouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS, denies)
                        @Suppress("UNCHECKED_CAST")
                        dispatchResult(requestCode, false as O)
                    }
                }
        }

    private fun answer(
        denies: Boolean,
        button: String,
        content: @Composable () -> Unit,
    ) {
        val owner = dialog(denies)
        rule.setContent { CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) { content() } }
        rule.onNodeWithText(button).performClick()
        rule.waitForIdle()
        assertEquals(1, asked, "the dialog was asked for")
    }

    private val onboarding: @Composable () -> Unit = {
        OnboardingDestination(wasRequested = false, onRequested = { recorded++ }, channelId = "alerts", onFinish = {})
    }
    private val banner: @Composable () -> Unit = {
        NotificationPermissionBanner(wasRequested = false, onRequested = { recorded++ }, channelId = "alerts")
    }

    @Test
    fun `closing the dialog from the first screen records nothing`() {
        answer(denies = false, "Allow notifications", onboarding)
        assertEquals(0, recorded)
    }

    @Test
    fun `denying from the first screen is recorded`() {
        answer(denies = true, "Allow notifications", onboarding)
        assertEquals(1, recorded)
    }

    @Test
    fun `closing the dialog from the banner records nothing`() {
        answer(denies = false, "Allow", banner)
        assertEquals(0, recorded)
    }

    @Test
    fun `a second ask without an answer is recorded, so the banner can offer settings`() {
        answer(denies = false, "Allow", banner)
        rule.onNodeWithText("Allow").performClick()
        rule.waitForIdle()
        assertEquals(1, recorded)
    }

    @Test
    fun `denying from the banner is recorded`() {
        answer(denies = true, "Allow", banner)
        assertEquals(1, recorded)
    }
}
