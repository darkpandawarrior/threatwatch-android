package io.github.darkpandawarrior.threatwatch.core.domain.map

import io.github.darkpandawarrior.threatwatch.core.domain.insight.valueKey

/** A country the map can show: [index] is what its land cells hold. */
data class AtlasCountry(
    val index: Int,
    val name: String,
    val longitude: Float,
    val latitude: Float,
)

/** A point of the grid, in cells from its top left corner. */
data class GridPoint(
    val column: Float,
    val row: Float,
)

/**
 * The world as a grid of cells, each the sea or one country, with a label point per country. Plain data made by
 * `scripts/make-world-map.py` from Natural Earth. It knows nothing about drawing.
 */
object WorldAtlas {
    const val COLUMNS = GRID_COLUMNS
    const val ROWS = GRID_ROWS
    private const val SEA = 0

    private class Entry(
        val country: AtlasCountry,
        val spellings: List<String>,
    )

    private val entries: List<Entry> by lazy {
        COUNTRY_TABLE.mapIndexed { i, line ->
            val (name, longitude, latitude, spellings) = line.split('|')
            Entry(AtlasCountry(i + 1, name, longitude.toFloat(), latitude.toFloat()), spellings.split(';'))
        }
    }

    private val bySpelling: Map<String, AtlasCountry> by lazy {
        entries.flatMap { entry -> entry.spellings.map { it to entry.country } }.toMap()
    }

    private val cells: IntArray by lazy {
        val grid = IntArray(COLUMNS * ROWS)
        var at = 0
        for (run in GRID_RUNS.split(' ')) {
            val colon = run.indexOf(':')
            val length = (if (colon < 0) run else run.substring(0, colon)).toInt()
            val owner = if (colon < 0) SEA else run.substring(colon + 1).toInt()
            grid.fill(owner, at, at + length)
            at += length
        }
        grid
    }

    /** The country a story's spelling names, or null when it names no country the map knows. */
    fun find(spelling: String): AtlasCountry? = valueKey(spelling)?.let(bySpelling::get)

    /** The country of a land cell, or null over the sea and outside the grid. */
    fun countryIndexAt(
        column: Int,
        row: Int,
    ): Int? =
        if (column !in 0 until COLUMNS || row !in 0 until ROWS) null else cells[row * COLUMNS + column].takeIf { it != SEA }

    /** Every land cell as (column, row, country index). */
    fun forEachLandCell(action: (column: Int, row: Int, country: Int) -> Unit) {
        for (at in cells.indices) {
            val owner = cells[at]
            if (owner != SEA) action(at % COLUMNS, at / COLUMNS, owner)
        }
    }

    /** Where a longitude and latitude fall on the grid. */
    fun project(
        longitude: Float,
        latitude: Float,
    ): GridPoint = GridPoint((longitude + 180f) / GRID_STEP_DEGREES, (GRID_TOP_DEGREES - latitude) / GRID_STEP_DEGREES)

    fun labelPoint(country: AtlasCountry): GridPoint = project(country.longitude, country.latitude)
}
