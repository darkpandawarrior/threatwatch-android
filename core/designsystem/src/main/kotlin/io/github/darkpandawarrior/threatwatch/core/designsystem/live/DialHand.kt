package io.github.darkpandawarrior.threatwatch.core.designsystem.live

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How far from the rim, and from a dot, a touch still counts: half of a 48 dp target. */
private val REACH = 24.dp

/** How long the hand stays on a tapped story before it goes back, so its title can be read. */
private const val HOLD_MS = 1_500L

private const val DEGREES = 360f

/**
 * The hand of the watch dial. It rests at now, follows a finger round the ring, and steps from story to story for a
 * keyboard or a screen reader. [story] is the key named in the middle. [onPick] is told which story to go to.
 */
@Stable
internal class DialHand(
    private val scope: CoroutineScope,
) {
    var story: String? by mutableStateOf(null)
        private set
    var focused: Boolean by mutableStateOf(false)

    /** Where the hand points while it is away from now, and how far ahead of now it still is on the way back. */
    private var held: Float? by mutableStateOf(null)
    private var lead by mutableFloatStateOf(0f)

    private var dragged: Float? = null
    private var move: Job? = null

    // Set after every composition.
    var dots: List<DialDot> = emptyList()
        set(value) {
            field = value
            if (story != null && value.none { it.key == story }) rest()
        }
    lateinit var now: () -> Instant
    lateinit var zone: ZoneId
    lateinit var haptics: HapticFeedback
    lateinit var spring: AnimationSpec<Float>
    var onPick: (String) -> Unit = {}

    /** The turn to draw the hand at, when now is at [nowTurn]. Read while drawing. */
    fun turn(nowTurn: Float): Float = held ?: (nowTurn + lead)

    private fun nowTurn(): Float = DialMath.dayFraction(now(), zone)

    private fun turnOf(dot: DialDot): Float = DialMath.dayFraction(dot.at, zone)

    private fun onFace(): List<DialDot> = now().let { at -> dots.filter { DialMath.onFace(it.at, at) } }

    fun dragFrom(turn: Float) {
        move?.cancel()
        dragged = turn
    }

    /** The finger is at [turn]: the nearest story is named, and each one passed ticks. */
    fun dragTo(turn: Float) {
        val stories = onFace()
        val turns = stories.map(::turnOf)
        val near = DialTouch.nearest(turn, turns) ?: return
        val from = dragged ?: turn
        if (turns.any { DialTouch.passed(from, turn, it) }) tick()
        dragged = turn
        held = turn
        story = stories[near].key
    }

    /** Goes to the named story, if there is one, and returns the hand. */
    fun go(): Boolean {
        val picked = story ?: return false
        rest()
        onPick(picked)
        return true
    }

    /** Lets go without picking. */
    fun rest(): Boolean {
        val away = story != null || held != null
        move?.cancel()
        dragged = null
        story = null
        move = scope.launch { home() }
        return away
    }

    /** A tap picks the dot under it, if there is one. */
    fun tap(
        at: Offset,
        ring: DialRing,
        reach: Float,
    ): Boolean {
        val (dot, away) =
            onFace()
                .map { dot ->
                    val radians = DialMath.degrees(turnOf(dot)).toRadians()
                    val out = ring.radius * DialTouch.dotShare(dot.key.hashCode())
                    dot to (Offset(ring.x + cos(radians) * out, ring.y + sin(radians) * out) - at).getDistance()
                }.minByOrNull { it.second } ?: return false
        if (away > reach) return false
        move?.cancel()
        story = dot.key
        tick()
        onPick(dot.key)
        move =
            scope.launch {
                swingTo(turnOf(dot))
                delay(HOLD_MS)
                story = null
                home()
            }
        return true
    }

    /** One story back in time ([by] is -1) or on (1), for a keyboard or a screen reader. It stays until picked. */
    fun step(by: Int): Boolean {
        val stories = onFace().sortedBy { it.at }
        val key = DialTouch.step(stories.map { it.key }, story, by) ?: return false
        val dot = stories.first { it.key == key }
        move?.cancel()
        story = key
        move = scope.launch { swingTo(turnOf(dot)) }
        return true
    }

    private fun tick() = haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)

    /** Moves the hand to [target] the short way round. */
    private suspend fun swingTo(target: Float) {
        val from = turn(nowTurn())
        swing(from, from + DialTouch.shortest(from, target)) { held = it }
    }

    private suspend fun home() {
        val nowTurn = nowTurn()
        lead = DialTouch.shortest(nowTurn, turn(nowTurn))
        held = null
        swing(lead, 0f) { lead = it }
    }

    // In degrees, so the spring's own idea of "arrived" is fine enough.
    private suspend fun swing(
        from: Float,
        to: Float,
        set: (Float) -> Unit,
    ) = animate(from * DEGREES, to * DEGREES, animationSpec = spring) { value, _ -> set(value / DEGREES) }
}

/**
 * Touch and keys for [hand]. Only a touch that starts on the ring counts, and only once it moves round the ring; a
 * movement across it is left unconsumed, so whatever scrolls can have it.
 */
internal fun Modifier.dialHand(hand: DialHand): Modifier =
    pointerInput(hand) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val ring = watchDialRing(size.width.toFloat(), size.height.toFloat())
            val reach = REACH.toPx()
            val start = down.position
            if (!DialTouch.onRing(ring, start.x, start.y, reach)) return@awaitEachGesture
            var turning = false
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                // Gone, or taken by something else (a scroll, or the system cancelling the touch).
                if (change == null || change.isConsumed) break
                val up = change.changedToUpIgnoreConsumed()
                if (!turning) {
                    if (up) {
                        if (hand.tap(change.position, ring, reach)) change.consume()
                        break
                    }
                    val moved = change.position - start
                    if (moved.getDistance() <= viewConfiguration.touchSlop) continue
                    if (!DialTouch.goesRound(ring, start.x, start.y, moved.x, moved.y)) break
                    turning = true
                    hand.dragFrom(DialTouch.turnAt(ring, start.x, start.y))
                }
                change.consume()
                if (up) {
                    hand.go()
                    turning = false
                    break
                }
                hand.dragTo(DialTouch.turnAt(ring, change.position.x, change.position.y))
            }
            if (turning) hand.rest()
        }
    }.onFocusChanged {
        if (hand.focused && !it.isFocused) hand.rest()
        hand.focused = it.isFocused
    }.onKeyEvent {
        if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
        when (it.key) {
            Key.DirectionLeft -> hand.step(-1)
            Key.DirectionRight -> hand.step(1)
            Key.Enter, Key.NumPadEnter, Key.DirectionCenter -> hand.go()
            Key.Escape -> hand.rest()
            else -> false
        }
    }.focusable()
