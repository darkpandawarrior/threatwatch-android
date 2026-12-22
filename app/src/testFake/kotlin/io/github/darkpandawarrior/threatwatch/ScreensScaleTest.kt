package io.github.darkpandawarrior.threatwatch

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import dagger.hilt.android.EntryPointAccessors
import io.github.darkpandawarrior.threatwatch.core.data.settings.AppSettings
import io.github.darkpandawarrior.threatwatch.core.testing.scaleResult
import io.github.darkpandawarrior.threatwatch.scale.ScaleEntryPoint
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.measureTime

/**
 * The real app on a fake server holding 10,000 stories and 500 subscriptions: the feed is scrolled a long way down
 * without the list jumping, the subscriptions are loaded, filtered and sorted, one is opened, and a search is run.
 * Times are this machine's under Robolectric, not a phone's. It draws no seed: every run makes the same moves.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class ScreensScaleTest {
    @get:Rule val rule = createEmptyComposeRule()

    private val app: Application = RuntimeEnvironment.getApplication()
    private var activity: ActivityController<MainActivity>? = null

    @Before
    fun setUp() {
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        runBlocking {
            AppSettings(app).run {
                setOnboardingSeen(true)
                setAppLock(false)
                setStartScreen("Feed")
            }
        }
        EntryPointAccessors.fromApplication(app, ScaleEntryPoint::class.java).backend()
            .update { it.copy(latencyMs = 0, storyCount = 10_000, subscriptionCount = 500, tokenTtlSeconds = 3_600) }
    }

    @After
    fun close() {
        shadowOf(Looper.getMainLooper()).idle()
        activity?.close()
    }

    private fun idle() {
        shadowOf(Looper.getMainLooper()).idle()
        rule.waitForIdle()
    }

    /** Waits on the wall clock; a wait that fails says what was on screen instead. */
    private fun await(matcher: SemanticsMatcher) {
        try {
            rule.waitUntil("${matcher.description} on screen", TIMEOUT) {
                shadowOf(Looper.getMainLooper()).idle()
                rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (e: ComposeTimeoutException) {
            val words =
                rule.onAllNodes(SemanticsMatcher("anything") { true }, useUnmergedTree = true).fetchSemanticsNodes().flatMap { node ->
                    node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
                }
            throw AssertionError("${e.message}; on screen: $words", e)
        }
    }

    private fun tap(matcher: SemanticsMatcher) {
        await(matcher)
        rule.onAllNodes(matcher).onFirst().performClick()
        idle()
    }

    private fun tab(name: String) = tap(hasText(name) and isSelectable())

    /** The words on every story card now on screen. */
    private fun cards(): List<String> =
        rule.onAllNodes(CARD).fetchSemanticsNodes().mapNotNull { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.joinToString("|") { it.text }
        }

    // DIAGNOSTIC, removed before this is finished: what has to have happened for a search never to settle?
    private fun begin() {
        activity = Robolectric.buildActivity(MainActivity::class.java).setup()
        await(hasText("Subscriptions"))
        rule.mainClock.advanceTimeBy(SPLASH_OVER_MS)
        await(CARD)
    }

    private fun scrollDown(steps: Int) =
        repeat(steps) {
            rule.onAllNodes(VERTICAL_LIST).onFirst().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, STEP_PX) }
            idle()
            if (it % 25 == 0) {
                val axis = rule.onAllNodes(VERTICAL_LIST).onFirst().fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
                val on = rule.onAllNodes(SemanticsMatcher("anything") { true }, useUnmergedTree = true).fetchSemanticsNodes()
                    .flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text.take(24) } }
                println("SCALE diag words=$on")
                println("SCALE diag step=$it cards=${cards().size} at=${axis.value()} heapMb=${(Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) shr 20} first=${cards().firstOrNull()?.take(60)}")
            }
        }

    private fun search() {
        activity!!.newIntent(Intent(Intent.ACTION_VIEW, Uri.parse("threatwatch://open/search")))
        rule.waitUntil("the open search bar", TIMEOUT) {
            shadowOf(Looper.getMainLooper()).idle()
            rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 2
        }
        println("SCALE diag bar open")
        try {
            rule.onAllNodes(hasSetTextAction()).onLast().performTextInput("hospital network")
            println("SCALE diag typed")
            await(hasText(STORY) and hasClickAction())
            println("SCALE diag found")
        } catch (e: Throwable) {
            rule.mainClock.autoAdvance = false
            repeat(3) {
                rule.mainClock.advanceTimeByFrame()
                shadowOf(Looper.getMainLooper()).idle()
            }
            println("SCALE diag ${e.javaClass.simpleName} cards=${cards().take(6)}")
            throw e
        }
    }

    @Test
    fun `diagnose 250 deep then search`() {
        begin()
        scrollDown(250)
        fun words() =
            rule.onAllNodes(SemanticsMatcher("anything") { true }, useUnmergedTree = true).fetchSemanticsNodes()
                .flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }
        fun heap() = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) shr 20
        println("SCALE diag after deep cards=${cards().size} heapMb=${heap()} max=${Runtime.getRuntime().maxMemory() shr 20} words=${words().take(40)}")
    }

    @org.junit.Ignore
    @Test
    fun `diagnose a detail then search`() {
        begin()
        tab("Subscriptions")
        await(hasText("All 500"))
        tap(hasText("watch", substring = true) and hasClickAction())
        await(hasContentDescription("Edit subscription"))
        search()
    }

    @Test
    fun `10,000 stories and 500 subscriptions through the real screens`() {
        val start =
            measureTime {
                activity = Robolectric.buildActivity(MainActivity::class.java).setup()
                await(hasText("Subscriptions"))
                rule.mainClock.advanceTimeBy(SPLASH_OVER_MS)
                await(hasText("10000 stories", substring = true))
                await(CARD)
            }

        // Down the feed, less than a screen at a time, so a card seen before a step must still be there after it.
        val seen = HashSet<String>()
        var jumps = 0
        var moved = 0
        var mostCards = 0
        val scrolling =
            measureTime {
                repeat(SCROLLS) {
                    val before = cards()
                    rule.onAllNodes(VERTICAL_LIST).onFirst().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, STEP_PX) }
                    idle()
                    val after = cards()
                    mostCards = maxOf(mostCards, after.size)
                    if (before.isNotEmpty() && after.none { it in before }) jumps++
                    if (after != before) moved++
                    seen += after
                }
            }

        val loading =
            measureTime {
                tab("Subscriptions")
                await(hasText("All 500"))
            }
        val switches = rule.onAllNodes(hasContentDescription("Alerts for", substring = true)).fetchSemanticsNodes().size
        val filtering =
            measureTime {
                tap(hasText("Paused", substring = true) and hasText("1", substring = true) and isSelectable())
                await(hasContentDescription("Alerts for", substring = true))
            }
        val sorting =
            measureTime {
                tap(hasText("Sort: Newest"))
                tap(hasText("Name"))
            }
        val opening =
            measureTime {
                tap(hasText("watch", substring = true) and hasClickAction())
                await(hasContentDescription("Edit subscription"))
            }
        val searching: Duration
        activity!!.newIntent(Intent(Intent.ACTION_VIEW, Uri.parse("threatwatch://open/search")))
        rule.waitUntil("the open search bar", TIMEOUT) {
            shadowOf(Looper.getMainLooper()).idle()
            rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 2
        }
        searching =
            measureTime {
                rule.onAllNodes(hasSetTextAction()).onLast().performTextInput("hospital network")
                await(hasText(STORY) and hasClickAction())
            }

        assertEquals(0, jumps, "times a scroll step left none of the cards that were on screen")
        assertTrue(moved > SCROLLS * 3 / 4, "the list moved on only $moved of $SCROLLS steps")
        assertTrue(mostCards <= MOST_CARDS, "$mostCards cards built at once")
        assertTrue(switches <= MOST_CARDS, "$switches rows built at once")
        scaleResult(
            "screens",
            "stories=10000 subscriptions=500 start=$start scrollSteps=$SCROLLS moved=$moved jumps=$jumps differentCardsSeen=${seen.size} " +
                "mostCardsBuilt=$mostCards in $scrolling; subscriptionsAllLoaded=$loading rowsBuilt=$switches filter=$filtering " +
                "sort=$sorting open=$opening search=$searching",
        )
    }

    private companion object {
        const val TIMEOUT = 60_000L
        const val SPLASH_OVER_MS = 4_000L
        const val SCROLLS = 250
        const val STEP_PX = 400f
        const val MOST_CARDS = 30
        const val STORY = "Ransomware group claims breach of regional hospital network"

        /** A story card: something to tap that says how long it takes to read. */
        val CARD = hasClickAction() and hasText("min read", substring = true)

        val VERTICAL_LIST = SemanticsMatcher("a list that scrolls down") { it.config.contains(SemanticsProperties.VerticalScrollAxisRange) && it.config.contains(SemanticsActions.ScrollBy) }
    }
}
