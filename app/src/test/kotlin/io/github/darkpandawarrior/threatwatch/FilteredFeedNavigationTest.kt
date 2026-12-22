package io.github.darkpandawarrior.threatwatch

import android.app.Application
import android.provider.Settings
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
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import io.github.darkpandawarrior.threatwatch.core.testing.FakeInsightRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeFeedCacheStatus
import io.github.darkpandawarrior.threatwatch.core.testing.FakeLiveCheck
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.feature.feed.FeedViewModel
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A tapped name has to show that name's stories, whatever was done to the list underneath. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class FilteredFeedNavigationTest {
    @get:Rule(order = -2) val drain = DrainFrames()

    @get:Rule val rule = createEmptyComposeRule()

    private lateinit var nav: NavHostController

    /** The real ViewModel of the list on screen. */
    private var onScreen: FeedViewModel? = null

    private val lockBit = FeedFilters(entities = SubscriptionFilters().with(FilterField.RansomwareFamilies, listOf("LockBit")))

    @Before
    fun setUp() {
        // Still sketches, so the test clock can go idle.
        Settings.Global.putFloat(RuntimeEnvironment.getApplication().contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        Robolectric.buildActivity(ComponentActivity::class.java).setup().get().setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = TestHome) {
                composable<TestHome> {}
                composable<TestStory> {}
                filteredFeedGraph(
                    nav,
                    viewModel = {
                        viewModel {
                            FeedViewModel(FakeNewsRepository(), FakeFeedCacheStatus(), createSavedStateHandle(), FakeLiveCheck(), FakeInsightRepository())
                        }
                            .also { onScreen = it }
                    },
                )
            }
        }
        rule.waitForIdle()
    }

    private fun go(move: NavHostController.() -> Unit) {
        rule.runOnUiThread { nav.move() }
        rule.waitForIdle()
    }

    @Test
    fun `a name whose list was edited opens a new list, not the edited one`() {
        go { openFiltered(lockBit) }
        val india = lockBit.copy(entities = lockBit.entities.with(FilterField.TargetCountries, listOf("India")))
        rule.runOnUiThread { onScreen!!.onFiltersChange(india) }
        rule.waitForIdle()
        go { navigate(TestStory) }

        go { openFiltered(lockBit) }

        assertEquals(lockBit, onScreen!!.filters.value)
        go { popBackStack() }
        assertTrue(nav.currentDestination!!.hasRoute<TestStory>(), "pushed over the story")
    }
}
