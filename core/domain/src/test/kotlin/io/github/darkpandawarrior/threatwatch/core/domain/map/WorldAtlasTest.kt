package io.github.darkpandawarrior.threatwatch.core.domain.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldAtlasTest {
    /** Every country the fake server's stories name. */
    private val named =
        listOf(
            "India", "United States", "United Kingdom", "Germany", "Japan", "Australia", "Brazil", "Singapore",
            "South Korea", "Indonesia", "Canada", "France", "Netherlands", "Ireland", "Israel",
        )

    private fun cellOf(
        longitude: Float,
        latitude: Float,
    ): Int? {
        val at = WorldAtlas.project(longitude, latitude)
        return WorldAtlas.countryIndexAt(at.column.toInt(), at.row.toInt())
    }

    @Test
    fun everyCountryTheSeedNamesHasAPosition() {
        named.forEach { assertNotNull(it, WorldAtlas.find(it)) }
    }

    @Test
    fun spellingsAndCaseFindTheSameCountry() {
        val states = WorldAtlas.find("United States")!!
        listOf("usa", " US ", "United States of America", "U.S.").forEach { assertEquals(it, states, WorldAtlas.find(it)) }
        assertEquals(WorldAtlas.find("United Kingdom"), WorldAtlas.find("UK"))
    }

    @Test
    fun whatIsNotACountryHasNoPosition() {
        listOf("Europe", "Global", "Atlantis", "", "  ").forEach { assertNull(it, WorldAtlas.find(it)) }
    }

    @Test
    fun theGridPutsCountriesWhereTheyAre() {
        assertEquals(WorldAtlas.find("India")!!.index, cellOf(78f, 22f))
        assertEquals(WorldAtlas.find("Brazil")!!.index, cellOf(-52f, -10f))
        assertEquals(WorldAtlas.find("Australia")!!.index, cellOf(134f, -25f))
        // Mid Atlantic.
        assertNull(cellOf(-35f, 30f))
        assertNull(WorldAtlas.countryIndexAt(-1, 0))
        assertNull(WorldAtlas.countryIndexAt(0, WorldAtlas.ROWS))
    }

    @Test
    fun indiaHasTheOutlineOfItsOfficialMap() {
        val india = WorldAtlas.find("India")!!.index
        assertEquals("Gilgit", india, cellOf(74.3f, 35.9f))
        assertEquals("Aksai Chin", india, cellOf(79.5f, 35.2f))
        assertEquals("Arunachal Pradesh", india, cellOf(94.5f, 28.2f))
    }

    @Test
    fun theRunsFillTheGridExactly() {
        var land = 0
        WorldAtlas.forEachLandCell { column, row, _ ->
            assertTrue(column in 0 until WorldAtlas.COLUMNS && row in 0 until WorldAtlas.ROWS)
            land++
        }
        assertTrue("land cells: $land", land in 3_000..5_000)
        assertEquals(WorldAtlas.COLUMNS * WorldAtlas.ROWS, GRID_RUNS.split(' ').sumOf { it.substringBefore(':').toInt() })
    }
}
