package io.github.darkpandawarrior.threatwatch.core.designsystem.live

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import kotlinx.coroutines.delay

/** The time between two moving frames: at most 30 a second. */
const val MOTION_FRAME_MS = 34L

/** The time between two frames once nobody has touched the screen for a while, and whenever nothing may move. */
const val MOTION_REST_MS = 1_000L

/** How long the screen stays at full rate after a touch or new data. */
const val MOTION_AWAKE_MS = 60_000L

/**
 * The one clock every moving part of a screen shares. Read [frame] or [playMs] inside a draw block only: they are
 * snapshot state, so a read there redraws and never recomposes.
 *
 *  - [frame] goes up on every tick, so numbers read in the draw phase stay current.
 *  - [playMs] is the time movement has run for. It stands while [still] is true.
 *  - After [MOTION_AWAKE_MS] with no [wake] it ticks once a second.
 */
@Stable
class MotionClock {
    var frame: Long by mutableLongStateOf(0L)
        private set
    var playMs: Long by mutableLongStateOf(0L)
        private set
    var resting: Boolean by mutableStateOf(false)
        private set

    /** True when nothing may move: reduced motion, battery saver, or another window is over this one. */
    var still: Boolean by mutableStateOf(false)

    /** How many parts on screen are reading the clock. With none it does not tick. */
    var users: Int by mutableIntStateOf(0)
        private set

    private var idleMs = 0L

    val periodMs: Long get() = if (still || resting) MOTION_REST_MS else MOTION_FRAME_MS

    /** A touch, or data that changed: full rate again for another minute. */
    fun wake() {
        idleMs = 0L
        resting = false
    }

    internal fun tick(elapsedMs: Long) {
        frame++
        if (!still) playMs += elapsedMs
        idleMs += elapsedMs
        if (idleMs >= MOTION_AWAKE_MS) resting = true
    }

    internal fun attach() {
        Snapshot.withoutReadObservation { users++ }
    }

    internal fun detach() {
        Snapshot.withoutReadObservation { users-- }
    }
}

/** The clock of the screen, or null where none was provided. */
val LocalMotionClock = staticCompositionLocalOf<MotionClock?> { null }

/**
 * Provides one clock to everything in [content], and wakes it on every touch without taking the touch away.
 * Inside another provider this adds nothing, so there is only ever one clock.
 */
@Composable
fun ProvideMotionClock(
    clock: MotionClock? = null,
    content: @Composable () -> Unit,
) {
    if (clock == null && LocalMotionClock.current != null) {
        content()
        return
    }
    val own = clock ?: remember { MotionClock() }
    RunMotionClock(own)
    CompositionLocalProvider(LocalMotionClock provides own) {
        Box(
            Modifier.pointerInput(own) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        own.wake()
                    }
                }
            },
            propagateMinConstraints = true,
        ) { content() }
    }
}

/** Ticks [clock] while its screen is showing and something on it is reading the time. */
@Composable
private fun RunMotionClock(clock: MotionClock) {
    val state by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val visible = state.isAtLeast(Lifecycle.State.STARTED)
    val reduced = LocalReducedMotion.current
    val saving = rememberPowerSaveMode()
    val still = reduced || saving || !LocalWindowInfo.current.isWindowFocused
    SideEffect { clock.still = still }
    // Coming back to the screen counts as looking at it.
    LaunchedEffect(visible) { if (visible) clock.wake() }
    val run = visible && clock.users > 0
    val period = if (still || clock.resting) MOTION_REST_MS else MOTION_FRAME_MS
    LaunchedEffect(clock, run, period) {
        if (!run) return@LaunchedEffect
        while (true) {
            delay(period)
            clock.tick(period)
        }
    }
}

/** The clock of this screen, running while [active]. Outside a provider the caller gets one of its own. */
@Composable
fun rememberMotionClock(active: Boolean = true): MotionClock {
    val clock = LocalMotionClock.current ?: remember { MotionClock() }.also { RunMotionClock(it) }
    DisposableEffect(clock, active) {
        if (active) clock.attach()
        onDispose { if (active) clock.detach() }
    }
    return clock
}

/** Wakes the clock of this screen each time [revision] changes. */
@Composable
fun WakeMotion(revision: Int) {
    val clock = LocalMotionClock.current ?: return
    LaunchedEffect(clock, revision) { clock.wake() }
}

/** Whether the battery saver is on, followed live. */
@Composable
private fun rememberPowerSaveMode(): Boolean {
    val context = LocalContext.current
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var saving by remember { mutableStateOf(power?.isPowerSaveMode == true) }
    DisposableEffect(context) {
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(
                    context: Context,
                    intent: Intent,
                ) {
                    saving = power?.isPowerSaveMode == true
                }
            }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        saving = power?.isPowerSaveMode == true
        onDispose { context.unregisterReceiver(receiver) }
    }
    return saving
}
