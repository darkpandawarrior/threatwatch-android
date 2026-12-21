package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion

/** The seed advances this many times a second: hand-drawn animation "on threes" at 24 fps looks like 8. */
const val BOIL_FPS = 8

/** Distinct hand-drawn versions of every shape; the boil cycles through them so paths are cached after one cycle. */
const val BOIL_VARIANTS = 4

/**
 * The pure clock behind [SketchClock]: scene time plus the boil variant, both advancing only while
 * [advance] is told it is playing. No Compose or Android types, so it is unit tested directly.
 */
class ClockCore(
    private val boilFps: Int = BOIL_FPS,
    private val variants: Int = BOIL_VARIANTS,
) {
    var timeNanos: Long = 0L
        private set
    var boil: Int = 0
        private set
    private var boilAccumNanos = 0L

    val timeMs: Long get() = timeNanos / 1_000_000L

    /** Returns true if [boil] changed. A paused clock changes nothing. */
    fun advance(
        dtNanos: Long,
        playing: Boolean,
        boilEnabled: Boolean = true,
    ): Boolean {
        if (!playing || dtNanos <= 0L) return false
        timeNanos += dtNanos
        if (!boilEnabled) return false
        boilAccumNanos += dtNanos
        val period = 1_000_000_000L / boilFps
        if (boilAccumNanos < period) return false
        val steps = (boilAccumNanos / period).toInt()
        boilAccumNanos -= steps * period
        boil = (boil + steps) % variants
        return true
    }
}

/**
 * ONE frame clock per scene. [timeMs] drives choreography at display rate, [boil] flips 8 times a second.
 * Read both inside `Canvas`/`drawWithCache` only: they are snapshot state, so a read in the draw phase
 * invalidates drawing and never recomposes the scene.
 */
@Stable
class SketchClock internal constructor() {
    private val core = ClockCore()

    var timeMs: Long by mutableLongStateOf(0L)
        private set
    var boil: Int by mutableIntStateOf(0)
        private set

    /** True when reduced motion is on: scenes then show their static key pose. */
    var reduced: Boolean = false
        internal set

    internal fun advance(
        dtNanos: Long,
        boilEnabled: Boolean,
    ) {
        val flipped = core.advance(dtNanos, playing = true, boilEnabled = boilEnabled)
        timeMs = core.timeMs
        if (flipped) boil = core.boil
    }
}

/**
 * Creates the clock for one scene. It ticks only while [playing], the OS has not asked for reduced
 * motion, and the lifecycle is at least STARTED (a scene in a backgrounded screen stops pulling frames).
 * A scene scrolled out of a lazy list leaves composition, which cancels the loop too.
 */
@Composable
fun rememberSketchClock(
    playing: Boolean = true,
    boil: Boolean = true,
): SketchClock {
    val reduced = LocalReducedMotion.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val active = playing && !reduced && lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    val clock = remember { SketchClock() }
    clock.reduced = reduced
    LaunchedEffect(active, boil) {
        if (!active) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            // A long gap (debugger, GC, resume) must not teleport the choreography.
            clock.advance((now - last).coerceAtMost(MAX_FRAME_NANOS), boil)
            last = now
        }
    }
    return clock
}

private const val MAX_FRAME_NANOS = 100_000_000L

/** Whether eyes are closed at [timeMs]: a 140 ms blink every ~3.4 s, offset per figure so a crowd does not blink in unison. */
fun blinkClosed(
    timeMs: Long,
    offsetMs: Long = 0L,
): Boolean {
    val t = (timeMs + offsetMs) % 3400L
    return t in 3200L..3340L
}
