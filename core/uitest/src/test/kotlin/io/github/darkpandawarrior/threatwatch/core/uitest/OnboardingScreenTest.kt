package io.github.darkpandawarrior.threatwatch.core.uitest

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.onboarding.OnboardingScreen
import io.github.darkpandawarrior.threatwatch.core.designsystem.permission.NotificationPermissionState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

private const val TITLE = "Hear about it first"
private const val BODY = "ThreatWatch lists new threat reports and notifies you when one of your subscriptions finds a match."

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class OnboardingScreenTest {
    @get:Rule val rule = createComposeRule()

    private var finished = 0
    private var allowed = 0
    private var openedSettings = 0

    private fun show(state: NotificationPermissionState = NotificationPermissionState.CanAsk) =
        rule.setScreen {
            OnboardingScreen(
                notification = state,
                onAllowNotifications = { allowed++ },
                onOpenNotificationSettings = { openedSettings++ },
                onFinish = { finished++ },
            )
        }

    @Test
    fun theOnePageSaysWhatTheAppDoesAndAsks() {
        val host = show()
        rule.onNodeWithText(TITLE).assertIsDisplayed()
        rule.onNodeWithText(BODY).assertIsDisplayed()
        rule.onNodeWithText("Next").assertDoesNotExist()
        rule.onNodeWithText("Skip").assertDoesNotExist()
        rule.assertSketchBudget()
        assertEquals(1, rule.sketchCount("sketch:full"))
        // Capture before the click: a pressed button mid ripple made this picture differ from run to run.
        rule.captureVariants(host, "onboarding")
        rule.onNodeWithText("Allow notifications").performClick()
        assertEquals(1, allowed)
        assertEquals(0, finished)
    }

    @Test
    fun notNowFinishesWithoutAsking() {
        show()
        rule.onNodeWithText("Not now").assertTouchHeightIsEqualTo(48.dp).performClick()
        assertEquals(1, finished)
        assertEquals(0, allowed)
    }

    @Test
    fun onceAnsweredGetStartedIsTheMainActionAndAskingAgainIsStillThere() {
        show(NotificationPermissionState.ShowRationale)
        rule.onNodeWithText("Not now").assertDoesNotExist()
        rule.onNodeWithText("Allow notifications").performClick()
        assertEquals(1, allowed)
        rule.onNodeWithText("Get started").performClick()
        assertEquals(1, finished)
    }

    @Test
    fun aDeniedPermissionOffersSettingsAndNeverBlocksDone() {
        show(NotificationPermissionState.PermanentlyDenied)
        rule.onNodeWithText("Open settings").performClick()
        assertEquals(1, openedSettings)
        rule.onNodeWithText("Get started").performClick()
        assertEquals(1, finished)
    }

    @Test
    fun grantedSaysSoAndStillFinishes() {
        show(NotificationPermissionState.Granted)
        rule.onNodeWithText("Notifications are on.").assertIsDisplayed()
        rule.onNodeWithText("Get started").performClick()
        assertEquals(1, finished)
    }

    @Test
    @Config(qualifiers = "w832dp-h384dp-land-mdpi")
    fun inLandscapeEveryWordCanBeReadAndTheDrawingSteps() {
        val host = show(NotificationPermissionState.PermanentlyDenied)
        assertEquals(0, rule.sketchCount("sketch:full"), "no room for the drawing")
        rule.onNodeWithText(TITLE).assertIsDisplayed()
        rule.captureVariants(host, "onboarding_landscape")
        rule.onNodeWithText(BODY).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Open settings").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Get started").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w393dp-h400dp-mdpi")
    fun inHalfASplitScreenEveryWordCanBeRead() {
        show()
        rule.onNodeWithText(TITLE).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(BODY).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Allow notifications").assertIsDisplayed()
        rule.onNodeWithText("Not now").assertIsDisplayed()
    }
}
