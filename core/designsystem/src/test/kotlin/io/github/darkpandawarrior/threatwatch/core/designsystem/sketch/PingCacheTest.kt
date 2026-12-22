package io.github.darkpandawarrior.threatwatch.core.designsystem.sketch

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class PingCacheTest {
    @Test
    fun aPulsingRingBuildsOnePathForEachWobbleAndNoMore() {
        val pen = RoughPen()
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(ImageBitmap(200, 200)), Size(200f, 200f)) {
            repeat(400) {
                pen.variant = it % BOIL_VARIANTS
                drawPing(pen, 100f, 100f, 86f, it / 397f % 1f, Color.Red)
            }
        }
        assertTrue(pen.cache.size <= BOIL_VARIANTS, "${pen.cache.size} paths for one ring")
    }
}
