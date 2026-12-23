package io.github.darkpandawarrior.threatwatch

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import io.github.darkpandawarrior.threatwatch.core.designsystem.navigation.navigateOnce
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget
import io.github.darkpandawarrior.threatwatch.core.domain.insight.LeftOut
import io.github.darkpandawarrior.threatwatch.core.domain.insight.Watch
import io.github.darkpandawarrior.threatwatch.core.domain.insight.WatchSeed
import io.github.darkpandawarrior.threatwatch.core.domain.insight.decodeWatchSeed
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FeedFiltersCodec
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.StoryCard
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.feature.alerts.AlertsRoute
import io.github.darkpandawarrior.threatwatch.feature.feed.FilteredFeedRoute
import io.github.darkpandawarrior.threatwatch.feature.story.StoryRoute
import io.github.darkpandawarrior.threatwatch.launch.LaunchTarget
import io.github.darkpandawarrior.threatwatch.feature.subscriptions.SubscriptionDetailRoute
import io.github.darkpandawarrior.threatwatch.feature.subscriptions.SubscriptionEditorRoute
import io.github.darkpandawarrior.threatwatch.feature.subscriptions.SubscriptionsRoute
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The moves between features, on a bare host with the real routes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ConnectedNavigationTest {
    @get:Rule(order = -2) val drain = DrainFrames()

    @get:Rule val rule = createEmptyComposeRule()

    private lateinit var nav: NavHostController

    /** The arguments of the editor or filtered feed on top, as its ViewModel would get them. */
    private var arguments: SavedStateHandle? = null

    private val akira = FeedFilters(entities = SubscriptionFilters().with(FilterField.Actors, listOf("Akira & Co / 100% \"?#\"")))

    @Before
    fun setUp() {
        Robolectric.buildActivity(ComponentActivity::class.java).setup().get().setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = TestHome) {
                composable<StoryRoute> {}
                composable<SettingsRoute> {}
                composable<TestHome> {}
                composable<TestStory> {}
                composable<AlertsRoute> {}
                composable<SubscriptionsRoute> {}
                composable<SubscriptionDetailRoute> {}
                composable<SubscriptionEditorRoute> { arguments = viewModel { Holder(createSavedStateHandle()) }.handle }
                composable<FilteredFeedRoute> { arguments = viewModel { Holder(createSavedStateHandle()) }.handle }
            }
        }
        rule.waitForIdle()
    }

    private fun go(move: NavHostController.() -> Unit) {
        rule.runOnUiThread { nav.move() }
        rule.waitForIdle()
    }

    private inline fun <reified T : Any> assertOn() = assertTrue(nav.currentDestination!!.hasRoute<T>(), "on ${nav.currentDestination?.route}")

    private fun back() = go { popBackStack() }

    /** How many screens one Back after another walks through before the start. */
    private fun depth(): Int {
        var depth = 0
        while (!nav.currentDestination!!.hasRoute<TestHome>()) {
            back()
            depth++
        }
        return depth
    }

    /** Both calls land before the screen has changed, as the two taps of a double tap do. */
    private fun twice(move: NavHostController.() -> Unit) =
        go {
            move()
            move()
        }

    @Test
    fun `a double tap on a subscription opens it once`() {
        twice { openSubscription("s1") }

        assertEquals(1, depth())
    }

    @Test
    fun `a double tap on a name opens its stories once`() {
        twice { openFiltered(akira) }

        assertEquals(1, depth())
    }

    @Test
    fun `a double tap on Watch opens one editor`() {
        twice { openWatch(Watch(WatchSeed("Akira", mapOf("actors" to listOf("Akira"))), emptyList())) }

        assertEquals(1, depth())
    }

    @Test
    fun `a double tap on a story opens it once, and another story still stacks`() {
        twice { navigateOnce(TestStory) }
        assertEquals(1, depth())

        go { navigateOnce(SubscriptionDetailRoute("s1")) }
        go { navigateOnce(SubscriptionDetailRoute("s2")) }
        assertEquals(2, depth())
    }

    @Test
    fun `filters reach the filtered feed whole`() {
        go { openFiltered(akira) }

        val sent = arguments!!.get<String>(FilteredFeedRoute.Args.ENCODED_FILTERS)!!
        assertEquals(akira, FeedFiltersCodec.decode(sent))
    }

    @Test
    fun `tapping the name of the list below goes back to it`() {
        go { openFiltered(akira) }
        go { navigate(TestStory) }

        go { openFiltered(akira) }

        assertOn<FilteredFeedRoute>()
        back()
        assertOn<TestHome>()
    }

    @Test
    fun `a different name is pushed`() {
        go { openFiltered(akira) }
        go { navigate(TestStory) }

        go { openFiltered(FeedFilters(cves = listOf("CVE-2026-0001"))) }

        assertOn<FilteredFeedRoute>()
        back()
        assertOn<TestStory>()
    }

    @Test
    fun `a story opened from a subscription does not stack a second detail`() {
        go { openSubscription("s1") }
        go { navigate(TestStory) }

        go { openSubscription("s1") }

        assertEquals("s1", nav.currentBackStackEntry!!.toRoute<SubscriptionDetailRoute>().id)
        back()
        assertOn<TestHome>()
    }

    @Test
    fun `another subscription is pushed`() {
        go { openSubscription("s1") }
        go { navigate(TestStory) }

        go { openSubscription("s2") }

        back()
        assertOn<TestStory>()
    }

    @Test
    fun `watch opens an editor carrying the seed and what was left out`() {
        val seed = WatchSeed("Akira", mapOf("actors" to listOf("Akira / Qilin?")))

        go { openWatch(Watch(seed, listOf(LeftOut.Tlp, LeftOut.SearchText))) }

        val handle = arguments!!
        assertNull(handle.get<String>(SubscriptionEditorRoute.Args.ID))
        assertEquals(seed, decodeWatchSeed(handle.get<String>(SubscriptionEditorRoute.Args.PREFILL)!!))
        assertContentEquals(arrayOf("Tlp", "SearchText"), handle.get<Array<String>>(SubscriptionEditorRoute.Args.LEFT_OUT))
    }

    @Test
    fun `nothing to watch opens nothing`() {
        go { openWatch(Watch(seed = null, leftOut = listOf(LeftOut.Cve))) }
        assertOn<TestHome>()
    }

    @Test
    fun `open subscriptions shows the list, from a detail above it or from anywhere else`() {
        go { navigate(SubscriptionsRoute) }
        go { openSubscription("s1") }
        go { openSubscriptions() }
        assertOn<SubscriptionsRoute>()
        back()
        assertOn<TestHome>()

        go { navigate(TestStory) }
        go { openSubscriptions() }
        assertOn<SubscriptionsRoute>()
        back()
        assertOn<TestHome>()
    }

    @Test
    fun `open subscriptions from a gone alert leaves the draft under it`() {
        go { navigate(SubscriptionsRoute) }
        go { navigate(SubscriptionEditorRoute()) }
        val draft = nav.currentBackStackEntry!!.id
        go { openAlert(AlertTarget("s1", "w1")) }

        go { openSubscriptions() }

        assertOn<SubscriptionsRoute>()
        back()
        assertOn<AlertsRoute>()
        back()
        assertEquals(draft, nav.currentBackStackEntry!!.id, "the same editor, so the same draft")
    }

    @Test
    fun `a draft with no list under it is not popped to show the list`() {
        go { openFiltered(akira) }
        go { navigate(SubscriptionEditorRoute()) }
        val draft = nav.currentBackStackEntry!!.id
        go { openAlert(AlertTarget("s1", "w1")) }

        go { openSubscriptions() }

        assertOn<SubscriptionsRoute>()
        back()
        back()
        assertEquals(draft, nav.currentBackStackEntry!!.id)
    }

    @Test
    fun `the editor of a list that is gone does not stay behind`() {
        go { navigate(SubscriptionEditorRoute()) }
        val draft = nav.currentBackStackEntry!!.id
        go { openAlert(AlertTarget("s1", "w1")) }
        go { navigate(SubscriptionEditorRoute("gone")) }

        go { openSubscriptions() }

        assertOn<SubscriptionsRoute>()
        back()
        assertOn<AlertsRoute>()
        back()
        assertEquals(draft, nav.currentBackStackEntry!!.id)
    }

    private class Holder(val handle: SavedStateHandle) : androidx.lifecycle.ViewModel()

    private val card = StoryCard("k1", "Title", "", Instant.parse("2026-12-22T12:00:00Z"), "Ransomware", 0)

    @Test
    fun `a double tap on a match opens its story once`() {
        twice { openStory(card, subscriptionId = "s1") }

        assertEquals(1, depth())
    }

    @Test
    fun `a double tap on an alerted story opens it once, over an alert`() {
        go { openAlert(AlertTarget("s1", "w1")) }
        twice { openStory(card, subscriptionId = "s1") }

        assertEquals(2, depth())
    }

    @Test
    fun `a widget link tapped twice opens its story once`() {
        go { nav.openLaunch(LaunchTarget.Story("k1")) {} }
        go { nav.openLaunch(LaunchTarget.Story("k1")) {} }

        assertEquals(1, depth())
    }

    @Test
    fun `the new subscription shortcut used twice leaves one editor over the list`() {
        go { nav.openLaunch(LaunchTarget.NewSubscription) {} }
        go { nav.openLaunch(LaunchTarget.NewSubscription) {} }

        assertOn<SubscriptionEditorRoute>()
        assertEquals(2, depth())
    }

    @Test
    fun `the same alert twice over a draft is shown once`() {
        go { navigate(SubscriptionEditorRoute()) }
        twice { openAlert(AlertTarget("s1", "w1")) }

        assertEquals(2, depth())
    }
}
