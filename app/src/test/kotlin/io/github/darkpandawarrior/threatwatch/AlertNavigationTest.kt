package io.github.darkpandawarrior.threatwatch

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionRepository
import io.github.darkpandawarrior.threatwatch.feature.alerts.AlertsRoute
import io.github.darkpandawarrior.threatwatch.feature.alerts.AlertsViewModel
import io.github.darkpandawarrior.threatwatch.feature.subscriptions.SubscriptionEditorRoute
import kotlinx.serialization.Serializable
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Serializable
internal data object TestHome

@Serializable
internal data object TestStory

/** A notification tap has to show that notification's window, whatever is on screen when it arrives. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AlertNavigationTest {
    @get:Rule(order = -2) val drain = DrainFrames()

    @get:Rule val rule = createEmptyComposeRule()

    private val repository = FakeSubscriptionRepository()
    private lateinit var nav: NavHostController

    /** The window the alerts screen on top is showing, read from its real ViewModel. */
    private var shown: String? = null

    private val first = AlertTarget("s1", "w1")
    private val second = AlertTarget("s1", "w2")

    @Before
    fun setUp() {
        Robolectric.buildActivity(ComponentActivity::class.java).setup().get().setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = TestHome) {
                composable<TestHome> {}
                composable<TestStory> {}
                composable<SubscriptionEditorRoute> {}
                composable<AlertsRoute> {
                    shown = viewModel { AlertsViewModel(repository, FakeNewsRepository(), createSavedStateHandle()) }.windowId
                }
            }
        }
        rule.waitForIdle()
    }

    private fun tap(target: AlertTarget) {
        rule.runOnUiThread { nav.openAlert(target) }
        rule.waitForIdle()
    }

    private fun back() {
        rule.runOnUiThread { nav.popBackStack() }
        rule.waitForIdle()
    }

    @Test
    fun `a second alert replaces the first on screen`() {
        tap(first)
        assertEquals("w1", shown)

        tap(second)

        assertEquals("w2", shown)
        assertEquals("s1" to "w2", repository.windowCalls.last())
        back()
        assertTrue(nav.currentDestination!!.hasRoute<TestHome>(), "one alerts entry, not a pile of them")
    }

    @Test
    fun `an alert tapped while a draft is open leaves the draft behind it`() {
        tap(first)
        rule.runOnUiThread { nav.navigate(SubscriptionEditorRoute()) }
        rule.waitForIdle()

        tap(second)

        assertEquals("w2", shown)
        back()
        assertTrue(nav.currentDestination!!.hasRoute<SubscriptionEditorRoute>(), "the draft is one Back away")
    }

    @Test
    fun `an alert tapped while a story is open over an older alert shows the new window`() {
        tap(first)
        rule.runOnUiThread { nav.navigate(TestStory) }
        rule.waitForIdle()

        tap(second)

        assertEquals("w2", shown)
        back()
        assertTrue(nav.currentDestination!!.hasRoute<TestHome>())
    }
}
