package io.github.darkpandawarrior.threatwatch

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import androidx.core.content.ContextCompat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.test.assertTrue
import io.github.darkpandawarrior.threatwatch.core.data.R as DataR

/**
 * Draws every icon at the sizes a device uses it and leaves a contact sheet in `build/icon-renders/`, to be looked at
 * after a change. The assertions hold what a picture does not show at a glance: the launcher mark stays inside the
 * adaptive icon's safe circle, and the one colour icons really are one colour.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IconRenderTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val density get() = context.resources.displayMetrics.density
    private val out = File("build/icon-renders").apply { mkdirs() }

    private fun render(
        id: Int,
        widthPx: Int,
        heightPx: Int = widthPx,
        tint: Int? = null,
    ): Bitmap {
        val drawable = checkNotNull(ContextCompat.getDrawable(context, id)).mutate()
        tint?.let(drawable::setTint)
        return Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888).also {
            drawable.setBounds(0, 0, widthPx, heightPx)
            drawable.draw(Canvas(it))
        }
    }

    private fun dp(value: Int) = (value * density).roundToInt()

    private fun Bitmap.opaque(): List<Pair<Int, Int>> {
        val pixels = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
        return pixels.indices.filter { Color.alpha(pixels[it]) > 8 }.map { it % width to it / width }
    }

    /** The adaptive icon as a launcher draws it: the inner 72dp of the two 108dp layers under a round mask. */
    private fun adaptive(
        sizePx: Int,
        background: Int,
        layer: Int,
        tint: Int? = null,
    ): Bitmap {
        val full = sizePx * 108 / 72
        val inset = (full - sizePx) / 2f
        return Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).also {
            val canvas = Canvas(it)
            canvas.clipPath(Path().apply { addCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f, Path.Direction.CW) })
            canvas.drawColor(background)
            canvas.drawBitmap(render(layer, full, tint = tint), -inset, -inset, null)
        }
    }

    @Test
    fun `both launcher layers stay inside the 66dp safe circle`() {
        for (id in listOf(R.drawable.ic_launcher_foreground, R.drawable.ic_launcher_monochrome)) {
            val size = 432 // 108dp at 4x, so a 33dp radius is 132px
            val pixels = render(id, size).opaque()
            assertTrue(pixels.isNotEmpty(), "nothing drawn")
            val furthest = pixels.maxOf { (x, y) -> hypot(x + 0.5 - size / 2, y + 0.5 - size / 2) }
            assertTrue(furthest <= size * 33 / 108.0, "reaches ${furthest * 108 / size}dp from the centre")
            // Large enough to be a logo: at least 48dp tall.
            assertTrue(pixels.maxOf { it.second } - pixels.minOf { it.second } >= size * 48 / 108)
        }
    }

    @Test
    fun `the status bar icon is white on nothing and keeps off the edges`() {
        val size = dp(24)
        val bitmap = render(DataR.drawable.ic_stat_alert, size)
        val pixels = bitmap.opaque()
        assertTrue(pixels.isNotEmpty())
        pixels.forEach { (x, y) ->
            val c = bitmap.getPixel(x, y)
            assertTrue(Color.red(c) > 240 && Color.green(c) > 240 && Color.blue(c) > 240, "coloured pixel at $x,$y")
            assertTrue(x in 1 until size - 1 && y in 1 until size - 1, "touches the edge at $x,$y")
        }
        // Mostly empty: a filled block would read as a blob in the status bar.
        assertTrue(pixels.size < size * size / 2)
    }

    @Test
    fun `renders every icon at its real sizes`() {
        val background = ContextCompat.getColor(context, R.color.ic_launcher_background)
        val rows =
            listOf(
                // Launcher at 48dp and 24dp, then themed light and dark, then the splash icon.
                listOf(
                    adaptive(dp(48), background, R.drawable.ic_launcher_foreground),
                    adaptive(dp(24), background, R.drawable.ic_launcher_foreground),
                    adaptive(dp(48), 0xFFD3E4FF.toInt(), R.drawable.ic_launcher_monochrome, tint = 0xFF001C38.toInt()),
                    adaptive(dp(48), 0xFF1F3044.toInt(), R.drawable.ic_launcher_monochrome, tint = 0xFFD3E4FF.toInt()),
                    adaptive(dp(24), 0xFF1F3044.toInt(), R.drawable.ic_launcher_monochrome, tint = 0xFFD3E4FF.toInt()),
                    render(R.drawable.ic_launcher_foreground, dp(96)),
                ),
                // Status bar and tile sizes.
                listOf(24, 18).map { render(DataR.drawable.ic_stat_alert, dp(it)) } +
                    render(DataR.drawable.ic_stat_alert, 24) + render(DataR.drawable.ic_stat_alert, 36),
                listOf(R.drawable.ic_shortcut_search, R.drawable.ic_shortcut_add, R.drawable.ic_shortcut_alerts)
                    .flatMap { listOf(render(it, dp(48)), render(it, dp(24))) },
                listOf(render(R.drawable.ic_widget_sentinel, dp(48)), render(R.drawable.ic_widget_preview, dp(250), dp(180))),
            )
        val gap = dp(16)
        val width = rows.maxOf { row -> row.sumOf { it.width + gap } } + gap
        val height = rows.sumOf { row -> row.maxOf { it.height } + gap } + gap
        val sheet = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(0xFF5B6B78.toInt())
        var y = gap
        for (row in rows) {
            var x = gap
            for (bitmap in row) {
                assertTrue(bitmap.opaque().isNotEmpty())
                canvas.drawBitmap(bitmap, x.toFloat(), y.toFloat(), null)
                x += bitmap.width + gap
            }
            y += row.maxOf { it.height } + gap
        }
        save(sheet, "sheet.png")

        // The smallest sizes blown up without smoothing, to see what the pixels do.
        val small = listOf(24, 36, 48).map { render(DataR.drawable.ic_stat_alert, it) }
        val zoom = Bitmap.createBitmap(960, 320, Bitmap.Config.ARGB_8888)
        val z = Canvas(zoom)
        z.drawColor(Color.BLACK)
        small.forEachIndexed { i, bitmap ->
            z.drawBitmap(bitmap, null, Rect(i * 320 + 16, 16, i * 320 + 304, 304), Paint().apply { isFilterBitmap = false })
        }
        save(zoom, "small.png")
    }

    private fun save(
        bitmap: Bitmap,
        name: String,
    ) = File(out, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
}
