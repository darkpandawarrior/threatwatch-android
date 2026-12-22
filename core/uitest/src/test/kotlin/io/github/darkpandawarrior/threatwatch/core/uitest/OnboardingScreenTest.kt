package io.github.darkpandawarrior.threatwatch.core.uitest

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.darkpandawarrior.threatwatch.core.designsystem.onboarding.OnboardingScreen
import io.github.darkpandawarrior.threatwatch.core.designsystem.permission.NotificationPermissionState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class OnboardingScreenTest {
    @get:Rule val rule = createComposeRule()

    private var finished = 0
    private var allowed = 0
    private var openedSettings = 0

    private fun show(
        state: NotificationPermissionState = NotificationPermissionState.CanAsk,
        initialPage: Int = 0,
    ) = rule.setScreen {
        OnboardingScreen(
            notification = state,
            onAllowNotifications = { allowed++ },
            onOpenNotificationSettings = { openedSettings++ },
            onFinish = { finished++ },
            initialPage = initialPage,
        )
    }

    @Test
    fun pageOneShowsTheWatchStoryAndExactlyOneFullScene() {
        val host = show()
        rule.onNodeWithText("The feed never sleeps").assertIsDisplayed()
        rule.assertSketchBudget()
        assertEquals(1, rule.sketchCount("sketch:full"))
        rule.captureVariants(host, "onboarding_p1")
    }

    @Test
    fun nextWalksThroughThreePagesAndDoneFinishes() {
        show()
        rule.onNodeWithText("Next").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Say what you care about").assertIsDisplayed()
        rule.onNodeWithText("Next").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Hear about it first").assertIsDisplayed()
        rule.onNodeWithText("Get started").assertDoesNotExist()
        rule.onNodeWithText("Not now").performClick()
        assertEquals(1, finished)
        assertEquals(0, allowed)
    }

    @Test
    fun skipFinishesFromTheFirstPage() {
        show()
        rule.onNodeWithText("Skip").performClick()
        assertEquals(1, finished)
    }

    @Test
    fun theNotificationPageAsksAndAllowReportsIt() {
        val host = show(NotificationPermissionState.CanAsk, initialPage = 2)
        rule.onNodeWithText("Hear about it first").assertIsDisplayed()
        rule.assertSketchBudget()
        // Capture before the click: a pressed button mid ripple made this picture differ from run to run.
        rule.captureVariants(host, "onboarding_p3")
        rule.onNodeWithText("Allow notifications").performClick()
        assertEquals(1, allowed)
        assertEquals(0, finished)
    }

    @Test
    fun onceAnsweredGetStartedIsTheMainActionAndAskingAgainIsStillThere() {
        show(NotificationPermissionState.ShowRationale, initialPage = 2)
        rule.onNodeWithText("Not now").assertDoesNotExist()
        rule.onNodeWithText("Allow notifications").performClick()
        assertEquals(1, allowed)
        rule.onNodeWithText("Get started").performClick()
        assertEquals(1, finished)
    }

    @Test
    fun aDeniedPermissionOffersSettingsAndNeverBlocksDone() {
        show(NotificationPermissionState.PermanentlyDenied, initialPage = 2)
        rule.onNodeWithText("Open settings").performClick()
        assertEquals(1, openedSettings)
        rule.onNodeWithText("Get started").performClick()
        assertEquals(1, finished)
    }

    @Test
    fun grantedSaysSoAndStillFinishes() {
        show(NotificationPermissionState.Granted, initialPage = 2)
        rule.onNodeWithText("Notifications are on.").assertIsDisplayed()
        rule.onNodeWithText("Get started").performClick()
        assertEquals(1, finished)
    }
}
