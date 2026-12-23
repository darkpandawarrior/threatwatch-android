package io.github.darkpandawarrior.threatwatch.feature.feed

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.DialDot
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.DialRing
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.DialTouch
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.WatchDial
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.watchDialRing
import io.github.darkpandawarrior.threatwatch.core.designsystem.testing.TestTheme
import io.github.darkpandawarrior.threatwatch.core.domain.LiveState
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.testing.card
import io.github.darkpandawarrior.threatwatch.core.uitest.captureVariants
import io.github.darkpandawarrior.threatwatch.core.uitest.pagingItemsOf
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.ZoneOffset
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The dial under a finger, the keys and a screen reader. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class FeedDialTouchTest {
    @get:Rule val rule = createComposeRule()

    private val zone = TimeZone.getDefault()

    @Before
    fun fixZone() = TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.UTC))

    @After
    fun restoreZone() = TimeZone.setDefault(zone)

    private val now = Instant.parse("2026-12-22T12:00:00Z")
    private val day = now.atZone(ZoneOffset.UTC).toLocalDate()
    private var ticks = 0
    private val haptics =
        object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                ticks++
            }
        }

    /** Story kN came out N+1 hours before noon: k0 at 11:00, k8 at 03:00, k19 at 16:00 the day before. */
    private fun rows(): List<FeedRow> =
        listOf<FeedRow>(FeedRow.Day(day)) +
            List(20) { FeedRow.Story(card("k$it").copy(publishedAt = now.minusSeconds(3_600L * (it + 1))), day) }

    @Composable
    private fun Feed(rows: List<FeedRow> = rows()) =
        CompositionLocalProvider(LocalHapticFeedback provides haptics) {
            FeedScreen(
                items = pagingItemsOf(rows),
                initialQuery = "",
                total = 20,
                offlineSince = null,
                sections = SectionsState.Loading,
                selectedSection = null,
                onQueryChange = {},
                onSectionSelected = {},
                onRetrySections = {},
                onOpenStory = {},
                filters = FeedFilters(),
                now = { now },
                live = LiveState(lastSuccessAt = now.minusSeconds(12)),
                nextAlertAt = null,
                loadedAt = null,
            )
        }

    private fun dial() = rule.onNodeWithTag("watch-dial")

    private fun ring(): DialRing {
        val size = dial().fetchSemanticsNode().size
        return with(rule.density) { watchDialRing(size.width.toFloat(), size.height.toFloat()) }
    }

    /** The point at [hour] on the face, [out] of the way from the centre to the rim. */
    private fun at(
        hour: Float,
        out: Float = 0.8f,
    ): Offset {
        val ring = ring()
        val angle = hour / 24f * 2f * PI.toFloat()
        return Offset(ring.x + sin(angle) * ring.radius * out, ring.y - cos(angle) * ring.radius * out)
    }

    private fun said() = dial().fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)?.replace('\u202f', ' ')

    private fun actions() = dial().fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty()

    private fun act(label: String) {
        val action = actions().first { it.label == label }
        rule.runOnUiThread { action.action() }
        rule.waitForIdle()
    }

    /** A finger put down at 6:30 and taken round to just past 3:00, left on the glass. */
    private fun dragToThree() {
        dial().performTouchInput {
            down(at(6.5f))
            var hour = 6.5f
            while (hour > 2.9f) {
                hour -= 0.1f
                moveTo(at(hour))
            }
        }
        rule.waitForIdle()
    }

    private fun lift() {
        dial().performTouchInput { up() }
        rule.waitForIdle()
    }

    @Test
    fun `a drag names the nearest story, ticks for each passed and goes there on lifting`() {
        rule.setScreen { Feed() }
        rule.waitForIdle()

        dragToThree()

        assertEquals("Title k8, Tue 3:00 AM", said())
        assertEquals(4, ticks, "6, 5, 4 and 3 o'clock")
        rule.onNodeWithText("Title k1").assertIsDisplayed()

        lift()

        rule.onNodeWithText("Title k8").assertIsDisplayed()
        rule.onNodeWithText("Title k1").assertDoesNotExist()
        assertNull(said(), "the hand is back at now")
        dial().assertIsDisplayed()
    }

    @Test
    fun `a tap on a dot goes to its story and then lets go`() {
        rule.setScreen { Feed() }
        rule.waitForIdle()
        val share = DialTouch.dotShare("k7".hashCode())

        dial().performTouchInput { click(at(4f, share)) }
        rule.waitForIdle()

        rule.onNodeWithText("Title k7").assertIsDisplayed()
        rule.onNodeWithText("Title k1").assertDoesNotExist()
        rule.mainClock.advanceTimeBy(2_000)
        rule.waitForIdle()
        assertNull(said())
    }

    @Test
    fun `a swipe up from the dial leaves the list and the hand alone`() {
        rule.setScreen { Feed() }
        rule.waitForIdle()

        // From the middle, and from the top of the ring, where up is across it.
        listOf(0f, 0.8f).forEach { out ->
            dial().performTouchInput { swipe(at(0f, out), at(0f, out) - Offset(0f, 200f)) }
            rule.waitForIdle()
        }

        assertNull(said())
        assertEquals(0, ticks)
        rule.onNodeWithText("Title k1").assertIsDisplayed()
    }

    @Test
    fun `whatever scrolls around the dial still gets a swipe across the ring`() {
        val scroll = ScrollState(0)
        var picked: String? = null
        rule.setScreen {
            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                WatchDial(
                    dots = listOf(DialDot("a", now.minusSeconds(3_600), Color.Red, "Title a")),
                    now = { now },
                    zone = ZoneOffset.UTC,
                    description = "dial",
                    onPick = { picked = it },
                    modifier = Modifier.fillMaxWidth().height(230.dp),
                )
                Spacer(Modifier.height(1_500.dp))
            }
        }
        rule.waitForIdle()

        dial().performTouchInput { swipe(at(0f), at(0f) - Offset(0f, 150f)) }
        rule.waitForIdle()

        assertTrue(scroll.value > 0, "the swipe scrolled")
        assertNull(picked)
    }

    @Test
    fun `a drag round the ring does not scroll what is around it`() {
        val scroll = ScrollState(0)
        var picked: String? = null
        rule.setScreen {
            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                Spacer(Modifier.height(100.dp))
                WatchDial(
                    dots = listOf(DialDot("a", now.minusSeconds(3_600), Color.Red, "Title a")),
                    now = { now },
                    zone = ZoneOffset.UTC,
                    description = "dial",
                    onPick = { picked = it },
                    modifier = Modifier.fillMaxWidth().height(230.dp),
                )
                Spacer(Modifier.height(1_500.dp))
            }
        }
        rule.waitForIdle()

        // At 6 o'clock on the face, the right hand side, round is downwards: the way a scroll goes too.
        dial().performTouchInput {
            down(at(6f))
            (1..10).forEach { moveTo(at(6f + it / 4f)) }
            up()
        }
        rule.waitForIdle()

        assertEquals(0, scroll.value)
        assertEquals("a", picked)
    }

    @Test
    fun `a screen reader steps through the stories and goes to one`() {
        rule.setScreen { Feed() }
        rule.waitForIdle()
        assertEquals(listOf("Previous story", "Next story"), actions().map { it.label })

        act("Previous story")
        assertEquals("Title k0, Tue 11:00 AM", said())
        act("Previous story")
        assertEquals("Title k1, Tue 10:00 AM", said())
        act("Next story")
        assertEquals("Title k0, Tue 11:00 AM", said())
        act("Next story")
        assertEquals("Title k19, Mon 4:00 PM", said(), "round to the oldest")
        rule.mainClock.advanceTimeBy(10_000)
        assertEquals("Title k19, Mon 4:00 PM", said(), "it waits to be picked")

        assertEquals(listOf("Previous story", "Next story", "Go to story", "Back to now"), actions().map { it.label })
        act("Back to now")
        assertNull(said())
        rule.onNodeWithText("Title k1").assertIsDisplayed()

        act("Next story")
        act("Go to story")

        rule.onNodeWithText("Title k19").assertIsDisplayed()
        assertNull(said())
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun `the arrow keys step and enter goes there`() {
        rule.setScreen { Feed() }
        rule.waitForIdle()
        dial().performSemanticsAction(SemanticsActions.RequestFocus)

        dial().performKeyInput { pressKey(Key.DirectionRight) }
        rule.waitForIdle()
        assertEquals("Title k19, Mon 4:00 PM", said())
        dial().performKeyInput { pressKey(Key.Enter) }
        rule.waitForIdle()

        rule.onNodeWithText("Title k19").assertIsDisplayed()
    }

    @Test
    fun `with no story on the face there is nothing to take hold of`() {
        val old = listOf<FeedRow>(FeedRow.Day(day), FeedRow.Story(card("old").copy(publishedAt = now.minusSeconds(90_000)), day))
        rule.setScreen { Feed(old) }
        rule.waitForIdle()

        dragToThree()

        assertEquals(emptyList(), actions())
        assertNull(said())
        assertEquals(0, ticks)
    }

    @Test
    fun `with motion on the hand travels, waits on a tapped story and goes back`() {
        var picked: String? = null
        rule.mainClock.autoAdvance = false
        rule.setContent {
            TestTheme(reduced = false) {
                WatchDial(
                    dots = listOf(DialDot("a", now.minusSeconds(21_600), Color.Red, "Title a")),
                    now = { now },
                    zone = ZoneOffset.UTC,
                    description = "dial",
                    onPick = { picked = it },
                    modifier = Modifier.fillMaxWidth().height(230.dp),
                )
            }
        }
        rule.mainClock.advanceTimeBy(100)

        dial().performTouchInput { click(at(6f, DialTouch.dotShare("a".hashCode()))) }
        rule.mainClock.advanceTimeBy(600)

        assertEquals("a", picked)
        assertEquals("Title a, Tue 6:00 AM", said())
        rule.mainClock.advanceTimeBy(3_000)
        assertNull(said())
    }

    @Test
    fun `the dial under a finger`() {
        // Real headline lengths and the server's section names, to see the colours and where a title is cut.
        val rows =
            rows().mapIndexed { i, row ->
                if (row !is FeedRow.Story) return@mapIndexed row
                val (section, title) = HEADLINES[(i - 1) % HEADLINES.size]
                FeedRow.Story(row.card.copy(sectionLabel = section, title = title, atAGlance = "Patches are out. Check exposed hosts first."), row.day)
            }
        val host = rule.setScreen { Feed(rows) }
        rule.waitForIdle()

        dragToThree()

        rule.captureVariants(host, "feed_dial_pointing")
    }
}

/** The ninth is the one [FeedDialTouchTest]'s drag ends on. */
private val HEADLINES =
    listOf(
        "Notable Vulnerabilities" to "Edge gateway flaw exploited before a fix shipped",
        "Incidents and Breaches" to "Payroll provider reports stolen employee records",
        "Ransomware Activity" to "Akira leak site lists three manufacturers",
        "Third-Party / Supply Chain Risk" to "Poisoned build package reaches CI runners",
        "Law Enforcement & Takedowns" to "Police seize servers behind a phishing kit",
        "Geopolitical / Nation-State Watch" to "Espionage group targets grid operators",
        "General Threat Activity" to "Fake update pages spread a new stealer",
        "Notable Vulnerabilities" to "Mail server bug allows code execution",
        "Ransomware Activity" to "Qilin affiliates pivot to ESXi with a signed driver",
        "Incidents and Breaches" to "Hospital group restores systems after an intrusion",
    )
