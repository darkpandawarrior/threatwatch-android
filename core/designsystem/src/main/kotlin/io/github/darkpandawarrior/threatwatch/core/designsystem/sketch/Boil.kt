package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import kotlinx.coroutines.delay

/** The seed advances this many times a second: hand-drawn animation "on threes" at 24 fps looks like 8. */
const val BOIL_FPS = 8

/** Scene updates a second. Never one for every display frame: a drawing on threes needs no more, and the phone can idle. */
private const val SKETCH_FPS = 20

/** A scene plays this long and then holds its pose. */
internal const val SKETCH_PLAY_MS = 15_000L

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
 * ONE clock per scene. [timeMs] drives choreography [SKETCH_FPS] times a second, [boil] flips 8 times a second.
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
 * Creates the clock for one scene. It ticks only while [playing], the OS has not asked for reduced motion, the
 * lifecycle is at least STARTED and the window has the focus (a sheet or a dialog over the scene takes it), and it
 * stops for good after [SKETCH_PLAY_MS]. A scene scrolled out of a lazy list leaves composition, which cancels it too.
 */
@Composable
fun rememberSketchClock(
    playing: Boolean = true,
    boil: Boolean = true,
): SketchClock {
    val reduced = LocalReducedMotion.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val focused = LocalWindowInfo.current.isWindowFocused
    val active = playing && !reduced && focused && lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    val clock = remember { SketchClock() }
    clock.reduced = reduced
    LaunchedEffect(active, boil) {
        if (!active) return@LaunchedEffect
        while (clock.timeMs < SKETCH_PLAY_MS) {
            delay(1_000L / SKETCH_FPS)
            clock.advance(1_000_000_000L / SKETCH_FPS, boil)
        }
    }
    return clock
}

/** Whether eyes are closed at [timeMs]: a 140 ms blink every ~3.4 s, offset per figure so a crowd does not blink in unison. */
fun blinkClosed(
    timeMs: Long,
    offsetMs: Long = 0L,
): Boolean {
    val t = (timeMs + offsetMs) % 3400L
    return t in 3200L..3340L
}
