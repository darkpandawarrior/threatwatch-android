package io.github.darkpandawarrior.threatwatch.feature.story

import android.os.Bundle
import android.os.Parcel
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.core.os.bundleOf
import androidx.lifecycle.DEFAULT_ARGS_KEY
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.darkpandawarrior.threatwatch.core.designsystem.testing.TestTheme
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.security.DefaultSecurityPolicy
import io.github.darkpandawarrior.threatwatch.core.testing.FakeNewsRepository
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionMatches
import io.github.darkpandawarrior.threatwatch.core.testing.story
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * The story is opened from the feed, from a subscription's matches, from a push (which lands on a window's
 * stories and opens one the same way) and by a bare link from the widget. Each arrives with different
 * arguments; folding has to work, and be remembered, for all of them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class StoryEntryPointsTest {
    @get:Rule val rule = createComposeRule()

    private val news = FakeNewsRepository()
    private val matches = FakeSubscriptionMatches()

    private val feed = arrayOf("activityKey" to "k1", "title" to "Title k1", "section" to "Ransomware")
    private val match = arrayOf("activityKey" to "k1", "subscriptionId" to "sub-7", "title" to "Title k1", "section" to "Ransomware")
    private val push = arrayOf("activityKey" to "k1", "subscriptionId" to "sub-from-push", "title" to "Title k1", "section" to "Ransomware")
    private val link = arrayOf("activityKey" to "k1")

    private fun viewModel(
        host: ActivityController<ComponentActivity>,
        args: Array<out Pair<String, String>>,
    ): StoryDetailViewModel {
        news.storyResults.add(Outcome.Success(story("k1")))
        matches.result = Outcome.Success(story("k1"))
        val activity = host.get()
        val extras = MutableCreationExtras(activity.defaultViewModelCreationExtras).apply { this[DEFAULT_ARGS_KEY] = bundleOf(*args) }
        val factory = viewModelFactory { initializer { StoryDetailViewModel(news, matches, DefaultSecurityPolicy(), createSavedStateHandle()) } }
        return ViewModelProvider.create(activity.viewModelStore, factory, extras)[StoryDetailViewModel::class]
    }

    /** Saves the activity's state, kills it, and starts a new one from the parcelled bytes, as after process death. */
    private fun survivesProcessDeath(args: Array<out Pair<String, String>>) {
        val before = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        viewModel(before, args).setCollapsed(setOf("Summary", "Source"))
        val saved = Bundle()
        before.saveInstanceState(saved).pause().stop().destroy()

        val parcel = Parcel.obtain()
        parcel.writeBundle(saved)
        parcel.setDataPosition(0)
        val restored = checkNotNull(parcel.readBundle(javaClass.classLoader))
        parcel.recycle()

        val after = Robolectric.buildActivity(ComponentActivity::class.java).create(restored).start().resume()
        val viewModel = viewModel(after, args)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(setOf("Summary", "Source"), viewModel.collapsed.value)
        assertEquals(StoryDetailState.Loaded(story("k1")), viewModel.state.value)
    }

    @Test
    fun `folded sections survive process death for a feed story`() {
        survivesProcessDeath(feed)
        assertEquals(emptyList(), matches.calls)
    }

    @Test
    fun `folded sections survive process death for a subscription match`() {
        survivesProcessDeath(match)
        assertEquals(listOf("sub-7" to "k1", "sub-7" to "k1"), matches.calls)
    }

    @Test
    fun `folded sections survive process death for a story opened after a push`() {
        survivesProcessDeath(push)
        assertEquals("sub-from-push" to "k1", matches.calls.last())
        assertEquals(0, news.storyCalls)
    }

    @Test
    fun `folded sections survive process death for a widget link`() {
        survivesProcessDeath(link)
        assertEquals(2, news.storyCalls)
    }

    @Test
    fun `the feed story folds on screen`() = foldsOnScreen(feed)

    @Test
    fun `the subscription match folds on screen`() = foldsOnScreen(match)

    @Test
    fun `the story opened after a push folds on screen`() = foldsOnScreen(push)

    private fun foldsOnScreen(args: Array<out Pair<String, String>>) {
        val viewModel = viewModel(Robolectric.buildActivity(ComponentActivity::class.java).setup(), args)
        rule.setContent { TestTheme { StoryDetailDestination(onBack = {}, viewModel = viewModel) } }
        rule.waitForIdle()
        val summary = hasText("Summary") and isHeading()
        rule.onNodeWithTag(STORY_LIST_TAG).performScrollToNode(summary)
        rule.onNode(summary).assert(hasStateDescription("Expanded")).performClick()
        rule.waitForIdle()
        rule.onNode(summary).assert(hasStateDescription("Collapsed"))
        assertEquals(setOf("Summary"), viewModel.collapsed.value)
    }
}
