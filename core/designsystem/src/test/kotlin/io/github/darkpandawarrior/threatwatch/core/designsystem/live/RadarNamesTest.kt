package io.github.darkpandawarrior.threatwatch.core.designsystem.live

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Where the names of the radar's dots go: never over each other or a dot, and left out when there is no room. */
class RadarNamesTest {
    private val bounds = Size(300f, 200f)

    private fun dot(
        x: Float,
        y: Float,
    ) = Rect(Offset(x, y), 8f)

    private fun boxes(
        spots: List<Offset?>,
        sizes: List<Size>,
    ) = spots.mapIndexedNotNull { i, at -> at?.let { Rect(it, sizes[i]) } }

    private fun assertClear(
        dots: List<Rect>,
        names: List<Rect>,
    ) {
        names.forEach { name ->
            assertTrue(name.left >= 0f && name.top >= 0f && name.right <= bounds.width && name.bottom <= bounds.height, "$name is outside")
            assertTrue(dots.none { it.overlaps(name) }, "$name is over a dot")
        }
        names.forEachIndexed { i, one -> names.drop(i + 1).forEach { assertTrue(!one.overlaps(it), "$one is over $it") } }
    }

    @Test
    fun `a name sits to the right of its dot when there is room`() {
        val spots = placeNames(listOf(dot(100f, 100f)), listOf(Size(40f, 16f)), bounds, 4f)
        assertEquals(Offset(112f, 92f), spots.single())
    }

    @Test
    fun `at the right edge the name goes to the other side`() {
        val at = assertNotNull(placeNames(listOf(dot(285f, 100f)), listOf(Size(40f, 16f)), bounds, 4f).single())
        assertTrue(at.x + 40f < 277f)
    }

    @Test
    fun `dots close together never get names over each other`() {
        val dots = List(6) { dot(140f + it * 9f, 95f + it % 2 * 12f) }
        val sizes = dots.map { Size(70f, 18f) }
        val spots = placeNames(dots, sizes, bounds, 4f)
        assertClear(dots, boxes(spots, sizes))
        assertTrue(spots.count { it != null } >= 2)
    }

    @Test
    fun `with no room the name is left out`() {
        assertNull(placeNames(listOf(dot(20f, 10f)), listOf(Size(400f, 16f)), bounds, 4f).single())
    }
}
