package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertTrue

/** A double tap on the list: both taps land before the screen has changed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SubscriptionListNavigationTest {
    @get:Rule val rule = createEmptyComposeRule()

    private lateinit var nav: NavHostController

    @Before
    fun setUp() {
        Robolectric.buildActivity(ComponentActivity::class.java).setup().get().setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = SubscriptionsRoute) {
                composable<SubscriptionsRoute> {}
                composable<SubscriptionDetailRoute> {}
                composable<SubscriptionEditorRoute> {}
            }
        }
        rule.waitForIdle()
    }

    private fun twice(move: NavController.() -> Unit) {
        rule.runOnUiThread {
            nav.move()
            nav.move()
        }
        rule.waitForIdle()
    }

    private fun assertOneBackToTheList() {
        rule.runOnUiThread { nav.popBackStack() }
        rule.waitForIdle()
        assertTrue(nav.currentDestination!!.hasRoute<SubscriptionsRoute>(), "on ${nav.currentDestination?.route}")
    }

    @Test
    fun `a double tap on a row opens it once`() {
        twice { openListed("s1") }
        assertOneBackToTheList()
    }

    @Test
    fun `a double tap on New opens one editor`() {
        twice { openNewSubscription() }
        assertOneBackToTheList()
    }
}
