package io.github.darkpandawarrior.threatwatch

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasAnyAncestor
import android.app.Application
import android.os.Looper
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import dagger.hilt.android.EntryPointAccessors
import io.github.darkpandawarrior.threatwatch.core.data.settings.AppSettings
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.network.FailureMode
import io.github.darkpandawarrior.threatwatch.core.testing.scaleResult
import io.github.darkpandawarrior.threatwatch.core.testing.scaleSeed
import io.github.darkpandawarrior.threatwatch.feature.debug.StressReport
import io.github.darkpandawarrior.threatwatch.scale.ScaleEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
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
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.measureTime

/**
 * Everything at once over the real app: the stress run works the repositories with faults on while the screens are
 * tapped, scrolled, backed out of, left and recreated at random, all from one seed. Nothing may crash; with the
 * faults lifted every tab must show its content again; and every pause switch must show what the server holds.
 * The seed fixes the choices; how replies and taps interleave is real time.
 */
@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
@Config(sdk = [35], qualifiers = "w393dp-h1600dp-mdpi")
class GraphWalkScaleTest {
    @get:Rule(order = -2) val drain = DrainFrames()

    @get:Rule val rule = createEmptyComposeRule()

    private val app: Application = RuntimeEnvironment.getApplication()
    private var activity: ActivityController<MainActivity>? = null
    private val uncaught = CopyOnWriteArrayList<Throwable>()
    private var handler: Thread.UncaughtExceptionHandler? = null

    private val entry get() = EntryPointAccessors.fromApplication(app, ScaleEntryPoint::class.java)

    @Before
    fun setUp() {
        handler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> uncaught += e }
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        runBlocking {
            AppSettings(app).run {
                setOnboardingSeen(true)
                setAppLock(false)
                setStartScreen("Feed")
            }
        }
        entry.backend().update { it.copy(latencyMs = 0, subscriptionCount = 50) }
    }

    @After
    fun close() {
        shadowOf(Looper.getMainLooper()).idle()
        activity?.close()
        Thread.setDefaultUncaughtExceptionHandler(handler)
    }

    private fun idle() {
        shadowOf(Looper.getMainLooper()).idle()
        rule.waitForIdle()
    }

    private fun launch() {
        activity = Robolectric.buildActivity(MainActivity::class.java).setup()
        idle()
        rule.mainClock.advanceTimeBy(SPLASH_OVER_MS)
    }

    private fun await(matcher: SemanticsMatcher) =
        rule.waitUntil("${matcher.description} on screen", TIMEOUT) {
            shadowOf(Looper.getMainLooper()).idle()
            rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }

    private fun back() {
        rule.runOnUiThread { activity!!.get().onBackPressedDispatcher.onBackPressed() }
        idle()
        // Back from the root leaves the app; coming back to it is a cold start.
        if (activity!!.get().isFinishing) {
            activity!!.pause().stop().destroy()
            launch()
        }
    }

    private fun SemanticsNode.words(): String =
        (config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()) + " " +
            config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()

    /** One thing a person might do, chosen by [random] from what is on screen. */
    private fun act(
        random: Random,
        done: MutableMap<String, Int>,
    ) {
        fun count(what: String) = done.merge(what, 1, Int::plus)
        val roll = random.nextInt(100)
        when {
            roll < 62 -> {
                val targets =
                    rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
                        .filter { node -> FORBIDDEN.none { node.words().contains(it, ignoreCase = true) } }
                if (targets.isEmpty()) return
                val target = targets[random.nextInt(targets.size)]
                // Gone between the look and the tap is an ordinary miss; an exception from the app is not caught.
                try {
                    rule.onNode(SemanticsMatcher("node ${target.id}") { it.id == target.id }).performClick()
                    count("tap")
                } catch (e: AssertionError) {
                    count("missed")
                }
            }
            roll < 72 -> {
                val tab = TABS[random.nextInt(TABS.size)]
                val matcher = hasText(tab) and isSelectable()
                if (rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()) {
                    rule.onAllNodes(matcher).onFirst().performClick()
                    count("tab")
                }
            }
            roll < 84 -> {
                val lists = rule.onAllNodes(SCROLLABLE)
                val size = lists.fetchSemanticsNodes().size
                if (size > 0) {
                    lists[random.nextInt(size)].performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, random.nextInt(-600, 900).toFloat()) }
                    count("scroll")
                }
            }
            roll < 97 -> {
                back()
                count("back")
            }
            else -> {
                activity!!.recreate()
                count("recreate")
            }
        }
        idle()
    }

    private fun serverList(): List<Subscription> =
        runBlocking(Dispatchers.Default) {
            checkNotNull((entry.insights().allSubscriptions() as? Outcome.Success)?.value) { "the server could not be read with the faults off" }
        }

    @Test
    fun `a random walk over the app with faults on ends with no crash, no stuck screen and the server's state`() {
        val seed = scaleSeed("graph-walk", 9009)
        val random = Random(seed)
        val done = sortedMapOf<String, Int>()
        var report: StressReport? = null
        val took =
            measureTime {
                launch()
                await(hasText("Watches"))
                // One thread of its own, so its delays and time limits run on real time beside the screens.
                val stress = CoroutineScope(Dispatchers.Default.limitedParallelism(1) + Job()).async { report = entry.stress().run(seed, STRESS_STEPS) }
                repeat(UI_STEPS) { step ->
                    try {
                        act(random, done)
                    } catch (e: Throwable) {
                        throw AssertionError("seed $seed: the app failed at screen step $step", e)
                    }
                }
                rule.waitUntil("the stress run to end", TIMEOUT) {
                    shadowOf(Looper.getMainLooper()).idle()
                    stress.isCompleted
                }
                runBlocking { stress.await() }
            }
        val result = checkNotNull(report)
        assertEquals(emptyList(), result.problems, "seed $seed: the stress run")
        assertEquals(emptyList(), uncaught.map { it.toString() }, "seed $seed: uncaught exceptions")

        // Faults off, start again from a cold start, and every tab has to show what it is for.
        entry.backend().update { it.copy(latencyMs = 0, failureMode = FailureMode.None) }
        activity!!.pause().stop().destroy()
        launch()
        await(hasText("Watches"))
        rule.onAllNodes(hasText("Now") and isSelectable()).onFirst().performClick()
        await(hasClickAction() and hasText("min read", substring = true))
        rule.onAllNodes(hasText("Map") and isSelectable() and hasAnyAncestor(hasTestTag("nav-bar") or hasTestTag("nav-rail"))).onFirst().performClick()
        await(hasText("Map"))
        rule.onAllNodes(hasText("Watches") and isSelectable()).onFirst().performClick()
        await(SWITCH)
        idle()

        val server = serverList().associateBy { it.name }
        var compared = 0
        rule.onAllNodes(SWITCH).fetchSemanticsNodes().forEach { node ->
            val name = node.config[SemanticsProperties.ContentDescription].joinToString().removePrefix("Alerts for ")
            val held = server[name] ?: return@forEach
            assertEquals(
                !held.isPaused,
                node.config[SemanticsProperties.ToggleableState] == ToggleableState.On,
                "seed $seed: the switch for $name against the server",
            )
            compared++
        }
        assertTrue(compared > 0, "seed $seed: no switch was on screen to compare")
        scaleResult(
            "graph-walk",
            "screenSteps=$UI_STEPS $done stressSteps=$STRESS_STEPS errorsAnswered=${result.errors} crashes=0 " +
                "switchesComparedWithServer=$compared wall=$took",
        )
    }

    private companion object {
        const val UI_STEPS = 250
        const val STRESS_STEPS = 200
        const val TIMEOUT = 60_000L
        const val SPLASH_OVER_MS = 4_000L
        val TABS = listOf("Now", "Map", "Watches")

        /** The debug console crashes the app on purpose, and signing out ends what the walk is comparing. */
        val FORBIDDEN = listOf("Lab", "Sign out", "Crash", "Delete everything")

        val SWITCH = hasContentDescription("Alerts for ", substring = true)

        val SCROLLABLE = SemanticsMatcher("something that scrolls") { it.config.contains(SemanticsActions.ScrollBy) }
    }
}
