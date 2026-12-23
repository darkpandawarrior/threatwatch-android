package io.github.darkpandawarrior.threatwatch.feature.insights.map

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.MOTION_NEWS_MS
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.MotionClock
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.placeNames
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.rememberMotionClock
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.sectionColor
import io.github.darkpandawarrior.threatwatch.core.domain.map.CountryHeat
import io.github.darkpandawarrior.threatwatch.core.domain.map.GridPoint
import io.github.darkpandawarrior.threatwatch.core.domain.map.WorldAtlas
import io.github.darkpandawarrior.threatwatch.core.model.Story
import kotlin.math.sqrt

private const val SELECTED_ZOOM = 2.6f
private const val CAMERA_MS = 700
private const val RIPPLE_MS = 1_800L
private const val RIPPLES_KEPT = 8
private const val NAMED = 5

private class Ripple(
    val at: GridPoint,
    val color: Color,
    val startMs: Long,
)

@Composable
internal fun isDarkTheme(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

/** The colour of a category on the map and beside it: the section's own, neutral for one the app does not know. */
@Composable
internal fun categoryColors(categories: Collection<String>): Map<String, Color> {
    val dark = isDarkTheme()
    val neutral = MaterialTheme.colorScheme.onSurfaceVariant
    return categories.associateWith { sectionColor(it, dark) ?: neutral }
}

/**
 * The world as dots, with each country of [heat] lit in the colour of its main category, brighter and with a wider
 * halo the more stories name it. [latest] is the newest story shown: its countries ripple when it changes and keep a
 * ring. Tapping a lit country calls [onPick], tapping elsewhere calls it with null. [most] is the count the
 * brightest country stands for, held still while a replay counts up to it.
 *
 * Nothing here draws a line between countries: the stories say who is targeted and never where from.
 */
@Composable
internal fun WorldDotMap(
    heat: List<CountryHeat>,
    most: Int,
    latest: Story?,
    selected: CountryHeat?,
    description: String,
    onPick: (CountryHeat?) -> Unit,
    modifier: Modifier = Modifier,
    clock: MotionClock = rememberMotionClock(!LocalReducedMotion.current),
) {
    val reduced = LocalReducedMotion.current
    val dark = isDarkTheme()
    val scheme = MaterialTheme.colorScheme
    val colors = categoryColors(heat.map { it.category })
    val sea = scheme.onSurfaceVariant.copy(alpha = if (dark) 0.28f else 0.34f)
    // Neutral, so passing light is never taken for a category colour.
    val light = if (dark) scheme.onSurface else scheme.surface
    val ink = scheme.onSurface
    val backing = scheme.surface.copy(alpha = 0.86f)

    val goal = selected?.place?.let { place -> WorldAtlas.labelPoint(place).let { Camera(SELECTED_ZOOM, it.column, it.row) } } ?: Camera.WORLD
    val motion = if (reduced) snap<Float>() else tween(CAMERA_MS)
    val zoom by animateFloatAsState(goal.zoom, motion, label = "zoom")
    val column by animateFloatAsState(goal.column, motion, label = "column")
    val row by animateFloatAsState(goal.row, motion, label = "row")

    val ripples = remember { mutableStateListOf<Ripple>() }
    val latestPlaces = latest?.let { story -> heat.filter { story.targetCountries.any { name -> name.trim() in it.spellings } } }.orEmpty()
    // Keyed on the story, so a window, a replay step or a live arrival each ripple once.
    LaunchedEffect(latest?.activityKey) {
        if (latest == null || reduced) return@LaunchedEffect
        clock.wake(MOTION_NEWS_MS)
        latestPlaces.forEach { held ->
            held.place?.let { ripples += Ripple(WorldAtlas.labelPoint(it), colors.getValue(held.category), clock.playMs) }
        }
        while (ripples.size > RIPPLES_KEPT) ripples.removeAt(0)
    }

    val measurer = rememberTextMeasurer()
    val nameStyle = MaterialTheme.typography.labelSmall.copy(color = ink, fontWeight = FontWeight.SemiBold)
    val pick by rememberUpdatedState(onPick)
    val held by rememberUpdatedState(heat)

    fun frameFor(box: Size) = MapFrame(box, Camera(zoom, column, row))

    fun strength(count: Int) = sqrt(count / most.coerceAtLeast(1).toFloat()).coerceAtMost(1f)

    Box(
        modifier
            .clipToBounds()
            .testTag("world-map")
            .clearAndSetSemantics { contentDescription = description }
            .pointerInput(goal) {
                detectTapGestures { at ->
                    pick(countryTapped(MapFrame(Size(size.width.toFloat(), size.height.toFloat()), goal), at, held, 28.dp.toPx()))
                }
            },
    ) {
        // Halos under the dots, outside the scanned layer.
        Spacer(
            Modifier.fillMaxSize().drawWithCache {
                val frame = frameFor(size)
                onDrawBehind {
                    heat.forEach { country ->
                        val place = country.place ?: return@forEach
                        val centre = frame.toScreen(WorldAtlas.labelPoint(place))
                        val color = colors.getValue(country.category)
                        val radius = frame.pitchX * (4f + 10f * strength(country.count))
                        drawCircle(
                            Brush.radialGradient(
                                listOf(color.copy(alpha = if (dark) 0.42f else 0.3f), Color.Transparent),
                                centre,
                                radius,
                            ),
                            radius,
                            centre,
                        )
                    }
                }
            },
        )
        Spacer(
            Modifier.fillMaxSize().scanLight(clock, light).drawWithCache {
                val frame = frameFor(size)
                val byIndex = heat.mapNotNull { country -> country.place?.let { it.index to country } }.toMap()
                val quiet = ArrayList<Offset>(4_000)
                val lit = HashMap<Int, ArrayList<Offset>>()
                WorldAtlas.forEachLandCell { c, r, index ->
                    val at = frame.toScreen(GridPoint(c + 0.5f, r + 0.5f))
                    if (index in byIndex) lit.getOrPut(index) { ArrayList() }.add(at) else quiet.add(at)
                }
                val dot = frame.pitchX * 0.7f
                onDrawBehind {
                    drawPoints(quiet, PointMode.Points, sea, dot, StrokeCap.Round)
                    byIndex.forEach { (index, country) ->
                        val color = colors.getValue(country.category).copy(alpha = 0.5f + 0.5f * strength(country.count))
                        val cells = lit[index]
                        if (cells != null) {
                            drawPoints(cells, PointMode.Points, color, frame.pitchX * 0.95f, StrokeCap.Round)
                        }
                        // A country smaller than a cell is its label point.
                        if (cells == null) country.place?.let { drawCircle(color, frame.pitchX * 1.3f, frame.toScreen(WorldAtlas.labelPoint(it))) }
                    }
                }
            },
        )
        Spacer(
            Modifier.fillMaxSize().drawWithCache {
                val frame = frameFor(size)
                val named = heat.filter { it.place != null }.take(NAMED)
                val pinned = if (selected != null && selected !in named) listOf(selected) + named else named
                val shown = pinned.filter { it.place != null }.sortedByDescending { it.name == selected?.name }
                val points = shown.map { frame.toScreen(WorldAtlas.labelPoint(it.place!!)) }
                val words = shown.map { measurer.measure("${it.name} ${it.count}", nameStyle, softWrap = false, maxLines = 1) }
                val pad = 3.dp.toPx()
                val spots =
                    placeNames(
                        dots = points.map { Rect(it, 4.dp.toPx()) },
                        names = words.map { Size(it.size.width + pad * 2, it.size.height + pad) },
                        bounds = size,
                        gap = 3.dp.toPx(),
                    )
                onDrawBehind {
                    latestPlaces.forEach { country ->
                        val place = country.place ?: return@forEach
                        drawCircle(ink, frame.pitchX * 2.6f, frame.toScreen(WorldAtlas.labelPoint(place)), style = Stroke(1.5.dp.toPx()))
                    }
                    ripple(ripples, frame, clock)
                    selected?.place?.let {
                        drawCircle(ink, frame.pitchX * 3.6f, frame.toScreen(WorldAtlas.labelPoint(it)), style = Stroke(2.dp.toPx()))
                    }
                    spots.forEachIndexed { i, at ->
                        if (at == null) return@forEachIndexed
                        val text = words[i]
                        drawRoundRect(backing, at, Size(text.size.width + pad * 2, text.size.height + pad), CornerRadius(6.dp.toPx()))
                        drawText(text, topLeft = at + Offset(pad, pad / 2f))
                    }
                }
            },
        )
    }
}

/** Rings spreading from the countries of a story that just showed. Reads the clock, so draw phase only. */
private fun DrawScope.ripple(
    ripples: List<Ripple>,
    frame: MapFrame,
    clock: MotionClock,
) {
    if (ripples.isEmpty() || clock.still) return
    val now = clock.playMs
    ripples.forEach { ripple ->
        val gone = (now - ripple.startMs) / RIPPLE_MS.toFloat()
        if (gone in 0f..1f) {
            drawCircle(
                ripple.color.copy(alpha = 1f - gone),
                frame.pitchX * (2f + 12f * gone),
                frame.toScreen(ripple.at),
                style = Stroke(2.dp.toPx()),
            )
        }
    }
}
