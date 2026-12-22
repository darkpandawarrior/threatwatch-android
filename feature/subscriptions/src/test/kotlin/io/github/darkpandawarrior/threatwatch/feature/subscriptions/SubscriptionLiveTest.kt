package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.testing.subscription
import io.github.darkpandawarrior.threatwatch.core.uitest.pagingItemsOf
import io.github.darkpandawarrior.threatwatch.core.uitest.setScreen
import io.github.darkpandawarrior.threatwatch.core.uitest.sketchCount
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.TimeZone
import kotlin.test.assertEquals

/** What moves on the subscriptions list, and the data that moves it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class SubscriptionLiveTest {
    @get:Rule val rule = createComposeRule()

    private val zone = TimeZone.getDefault()

    @Before
    fun fixZone() = TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.UTC))

    @After
    fun restoreZone() = TimeZone.setDefault(zone)

    private val now = Instant.parse("2026-12-22T09:00:00Z")

    private val daily = subscription("d", "Zero days", cadence = Cadence.Daily(LocalTime.of(18, 0)), timezone = ZoneOffset.UTC, nextFireAt = now.plusSeconds(9 * 3_600L))
    private val realtime = subscription("r", "Qilin watch")
    private val asleep = List(2) { subscription("p$it", "Asleep $it", isPaused = true) }

    @Composable
    private fun Screen(
        subs: List<Subscription>,
        lastCheckAt: Instant? = now.minusSeconds(12),
    ) = SubscriptionsScreen(
        items = pagingItemsOf(subs),
        pauseStates = emptyMap(),
        shakes = emptyMap(),
        now = now,
        snackbar = remember { SnackbarHostState() },
        onOpen = {},
        onCreate = {},
        onPausedChange = { _, _ -> },
        onDelete = {},
        clockNow = { now },
        lastCheckAt = lastCheckAt,
    )

    private fun count(tag: String) = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().size

    private fun show(
        subs: List<Subscription>,
        lastCheckAt: Instant? = now.minusSeconds(12),
    ) {
        rule.setScreen { Screen(subs, lastCheckAt) }
        rule.waitForIdle()
    }

    @Test
    fun `a scheduled card counts down to its next alert with a draining bar`() {
        show(listOf(daily))
        assertEquals(1, count("countdown"))
        assertEquals(1, count("drain"))
    }

    @Test
    fun `a paused card has no countdown and says nobody is watching`() {
        show(listOf(daily.copy(isPaused = true)))
        assertEquals(0, count("countdown"))
        rule.onNode(hasText("Paused. Nobody is watching this."), useUnmergedTree = true).assertIsDisplayed()
        assertEquals(1, rule.sketchCount("sketch:full"), "the guard sleeps on it")
    }

    @Test
    fun `only one guard sleeps however many cards are paused`() {
        show(asleep)
        assertEquals(1, rule.sketchCount("sketch:full") + rule.sketchCount("sketch:mini"))
    }

    @Test
    fun `an as it happens card beats with the live check and says when it last answered`() {
        show(listOf(realtime))
        rule.onNode(hasText("As it happens"), useUnmergedTree = true).assertIsDisplayed()
        assertEquals(1, count("check-pulse"))
        assertEquals(1, rule.onAllNodes(hasContentDescription("Last check at 8:59", substring = true), useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test
    fun `before any check has answered there is no time to report`() {
        show(listOf(realtime), lastCheckAt = null)
        assertEquals(0, rule.onAllNodes(hasContentDescription("Last check", substring = true), useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test
    fun `with every watch on the guard is on his rounds`() {
        show(listOf(daily, realtime))
        assertEquals(1, rule.sketchCount("sketch:full"))
    }
}
