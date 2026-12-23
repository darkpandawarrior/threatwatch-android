package io.github.darkpandawarrior.threatwatch.feature.insights.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import io.github.darkpandawarrior.threatwatch.core.domain.map.CountryHeat
import io.github.darkpandawarrior.threatwatch.core.domain.map.GridPoint
import io.github.darkpandawarrior.threatwatch.core.domain.map.WorldAtlas
import kotlin.math.floor
import kotlin.math.min

/**
 * Rows sit a little further apart than columns, so the map is not squat on a phone. A box taller than that spreads
 * them further, up to [STRETCH_MOST], so the height goes to the map and not to sea above and below it.
 */
private const val STRETCH = 1.2f
private const val STRETCH_MOST = 1.5f

/** Which part of the grid is looked at: [zoom] times the whole world, centred on [column], [row]. */
internal data class Camera(
    val zoom: Float,
    val column: Float,
    val row: Float,
) {
    companion object {
        val WORLD = Camera(1f, WorldAtlas.COLUMNS / 2f, WorldAtlas.ROWS / 2f)
    }
}

/**
 * Where grid cells land in a box of [box] pixels. At zoom 1 the whole world fits; closer in, the focus is
 * centred as far as the map's edges allow.
 */
internal class MapFrame(
    val box: Size,
    camera: Camera,
) {
    val pitchX = min(box.width / WorldAtlas.COLUMNS, box.height / (WorldAtlas.ROWS * STRETCH)) * camera.zoom
    val pitchY = pitchX * (box.height * camera.zoom / (WorldAtlas.ROWS * pitchX)).coerceIn(STRETCH, STRETCH_MOST)
    private val left = edge(box.width, WorldAtlas.COLUMNS * pitchX, camera.column * pitchX)
    private val top = edge(box.height, WorldAtlas.ROWS * pitchY, camera.row * pitchY)

    fun toScreen(point: GridPoint): Offset = Offset(left + point.column * pitchX, top + point.row * pitchY)

    fun toGrid(at: Offset): GridPoint = GridPoint((at.x - left) / pitchX, (at.y - top) / pitchY)

    private fun edge(
        room: Float,
        map: Float,
        focus: Float,
    ): Float = if (map <= room) (room - map) / 2f else (room / 2f - focus).coerceIn(room - map, 0f)
}

/**
 * The targeted country a tap means: one whose label is right under the finger (a city state inside a
 * neighbour's cells), else the one whose land was touched, else the nearest label within [reach].
 */
internal fun countryTapped(
    frame: MapFrame,
    at: Offset,
    heat: List<CountryHeat>,
    reach: Float,
): CountryHeat? {
    val placed = heat.mapNotNull { held -> held.place?.let { held to (frame.toScreen(WorldAtlas.labelPoint(it)) - at).getDistance() } }
    val nearest = placed.minByOrNull { it.second }
    if (nearest != null && nearest.second <= reach / 2f) return nearest.first
    val cell = frame.toGrid(at)
    val index = WorldAtlas.countryIndexAt(floor(cell.column).toInt(), floor(cell.row).toInt())
    return heat.firstOrNull { index != null && it.place?.index == index }
        ?: nearest?.takeIf { it.second <= reach }?.first
}
