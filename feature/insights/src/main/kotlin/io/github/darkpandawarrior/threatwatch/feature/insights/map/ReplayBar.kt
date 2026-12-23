package io.github.darkpandawarrior.threatwatch.feature.insights.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.MOTION_FRAME_MS
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.domain.map.Replay
import io.github.darkpandawarrior.threatwatch.feature.insights.R
import io.github.darkpandawarrior.threatwatch.feature.insights.RadarWindow
import java.time.ZoneId
import kotlinx.coroutines.delay

/** How long the whole window takes to play. */
private const val PLAY_MS = 14_000f

/** One day (or hour) at a time when motion is reduced. */
private const val STEP_MS = 900L

/**
 * Where a replay stands: [position] is the share of the window shown, 1 being all of it. Kept apart from the
 * screen so the map, the counters and the bar read the same value.
 */
@Stable
internal class ReplayState(
    start: Float = 1f,
) {
    companion object {
        /** Where it stands outlives rotation; a replay that was running comes back paused there. */
        val Saver = Saver<ReplayState, Float>(save = { it.position }, restore = { ReplayState(it) })
    }

    var position by mutableFloatStateOf(start)
    var playing by mutableStateOf(false)

    /** A finger is on the bar. */
    var scrubbing by mutableStateOf(false)

    fun toggle() {
        if (!playing && position >= 1f) position = 0f
        playing = !playing
    }

    fun scrubTo(to: Float) {
        playing = false
        scrubbing = true
        position = to
    }
}

/**
 * The replay of one window: it starts at the end, plays while the screen is in front, and ticks the phone on
 * each new day (each hour in a window of a day).
 */
@Composable
internal fun rememberReplayState(
    replay: Replay,
    window: RadarWindow,
    zone: ZoneId,
): ReplayState {
    val state = rememberSaveable(window, saver = ReplayState.Saver) { ReplayState() }
    val reduced = LocalReducedMotion.current
    LaunchedEffect(state.playing, replay, reduced) {
        while (state.playing) {
            delay(if (reduced) STEP_MS else MOTION_FRAME_MS)
            val step = if (reduced) replay.stepSize else MOTION_FRAME_MS / PLAY_MS
            state.position = (state.position + step).coerceAtMost(1f)
            if (state.position >= 1f) state.playing = false
        }
    }
    LifecycleStartEffect(state) { onStopOrDispose { state.playing = false } }
    val haptic = LocalHapticFeedback.current
    val step by remember(replay, state, zone) { derivedStateOf { replay.stepAt(state.position, zone) } }
    LaunchedEffect(step) {
        // Only what the reader set going: a refresh that moves the window says nothing.
        if (state.playing || state.scrubbing) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }
    return state
}

/**
 * The play button and the time bar. The bar is the window itself: a column per slice, as tall as its stories and
 * split by category, lit up to where the replay stands. [said] is where it stands, for a screen reader.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReplayBar(
    replay: Replay,
    state: ReplayState,
    window: RadarWindow,
    said: () -> String,
    modifier: Modifier = Modifier,
) {
    val bins =
        remember(replay, window) {
            replay.histogram(
                when (window) {
                    RadarWindow.Day -> 24
                    RadarWindow.Week -> 28
                    RadarWindow.Month -> 30
                },
            ).map { slice -> slice.groupBy { it.sectionLabel }.mapValues { it.value.size }.toSortedMap() }
        }
    val categories = remember(replay) { replay.stories.map { it.sectionLabel }.distinct() }
    val colors = categoryColors(categories)
    val most = bins.maxOfOrNull { it.values.sum() }?.coerceAtLeast(1) ?: 1
    val track = MaterialTheme.colorScheme.outlineVariant
    val handle = MaterialTheme.colorScheme.primary
    val label = stringResource(R.string.map_time_bar)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m), verticalAlignment = Alignment.CenterVertically) {
        FilledTonalButton(onClick = state::toggle, enabled = replay.stories.isNotEmpty()) {
            Text(stringResource(if (state.playing) R.string.map_pause else R.string.map_replay))
        }
        val standing = said()
        val slider = rememberSliderState(state.position)
        // The replay moves the bar; a finger moves the replay.
        slider.value = state.position
        Slider(
            state = slider,
            onValueChange = state::scrubTo,
            onValueChangeFinished = { state.scrubbing = false },
            enabled = replay.stories.isNotEmpty(),
            modifier =
                Modifier.weight(1f).testTag("time-bar").semantics {
                    contentDescription = label
                    stateDescription = standing
                },
            thumb = { Box(Modifier.size(4.dp, 44.dp).background(handle, CircleShape)) },
            track = {
                Canvas(Modifier.fillMaxWidth().height(36.dp)) {
                    val pitch = size.width / bins.size
                    val gap = 1.5.dp.toPx()
                    val floor = 3.dp.toPx()
                    bins.forEachIndexed { i, slice ->
                        val lit = (i + 0.5f) / bins.size <= state.position
                        val x = i * pitch
                        drawRoundRect(track, Offset(x, size.height - floor), Size(pitch - gap, floor), CornerRadius(floor / 2))
                        var top = size.height - floor
                        slice.forEach { (category, count) ->
                            val tall = count / most.toFloat() * (size.height - floor)
                            top -= tall
                            drawRect(colors.getValue(category).copy(alpha = if (lit) 1f else 0.25f), Offset(x, top), Size(pitch - gap, tall))
                        }
                    }
                }
            },
        )
    }
}
