package io.github.darkpandawarrior.threatwatch.feature.insights.map

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import io.github.darkpandawarrior.threatwatch.core.designsystem.live.MotionClock

private const val PASS_MS = 9_000L

/** How far the light's tail reaches, as a share of the width. */
private const val TAIL = 0.22f

/** Brightens what is already drawn as the beam passes it, so only the land lights up and never the sea. */
internal const val SCAN_SHADER = """
uniform shader content;
uniform float width;
uniform float beam;
layout(color) uniform half4 light;

half4 main(float2 at) {
    half4 c = content.eval(at);
    if (c.a <= 0.0) return c;
    float behind = beam - at.x;
    float lit = behind < 0.0 ? 0.0 : exp(-behind / (width * 0.13));
    float alpha = min(1.0, c.a * (1.0 + 2.2 * lit));
    half3 colour = mix(c.rgb / c.a, light.rgb, half(0.85 * lit));
    return half4(colour * alpha, alpha);
}
"""

/** Where the beam is in a box [width] wide, or null when nothing may move. Call it from a draw phase only. */
private fun beamAt(
    clock: MotionClock,
    width: Float,
): Float? = if (clock.still) null else (clock.playMs % PASS_MS) / PASS_MS.toFloat() * width * (1f + TAIL)

/**
 * A slow light passing over what the modified element draws. A shader on Android 13 and later, a plain
 * gradient below. The AGSL pattern (compile once, set uniforms each draw) is adapted from the author's earlier code.
 */
@Composable
internal fun Modifier.scanLight(
    clock: MotionClock,
    light: Color,
): Modifier =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) shaderScan(clock, light) else gradientScan(clock, light)

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun Modifier.shaderScan(
    clock: MotionClock,
    light: Color,
): Modifier {
    // A device that refuses the shader shows the map without the light.
    val shader = remember { runCatching { RuntimeShader(SCAN_SHADER) }.getOrNull() } ?: return this
    return graphicsLayer {
        renderEffect =
            beamAt(clock, size.width)?.let { beam ->
                shader.setFloatUniform("width", size.width)
                shader.setFloatUniform("beam", beam)
                shader.setColorUniform("light", light.toArgb())
                RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
            }
    }
}

private fun Modifier.gradientScan(
    clock: MotionClock,
    light: Color,
): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val beam = beamAt(clock, size.width) ?: return@drawWithContent
        val tail = size.width * TAIL
        drawRect(
            Brush.horizontalGradient(
                0f to Color.Transparent,
                0.95f to light.copy(alpha = 0.6f),
                1f to Color.Transparent,
                startX = beam - tail,
                endX = beam,
            ),
            blendMode = BlendMode.SrcAtop,
        )
    }
