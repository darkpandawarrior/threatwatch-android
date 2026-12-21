package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.R
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.theme.TlpColors
import io.github.darkpandawarrior.threatwatch.core.model.Tlp
import androidx.compose.foundation.background

/**
 * `TLP:AMBER`-style marking in the protocol's own colours on black (the convention analysts read at a
 * glance, identical in both themes). [glow] adds a soft halo that breathes (still under reduced motion).
 * `AMBER+STRICT` is also underlined so it is distinguishable from AMBER without relying on colour alone.
 */
@Composable
fun TlpBadge(
    tlp: Tlp,
    modifier: Modifier = Modifier,
    glow: Boolean = false,
) {
    val color = TlpColors.of(tlp)
    val label = TlpColors.label(tlp)
    val shape = DesignTokens.Shape.badge
    val haloAlpha =
        if (glow && !LocalReducedMotion.current) {
            val t = rememberInfiniteTransition(label = "tlpGlow")
            val a by t.animateFloat(
                0.16f,
                0.38f,
                infiniteRepeatable(tween(GLOW_MS, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "tlpGlowAlpha",
            )
            a
        } else if (glow) {
            0.26f
        } else {
            0f
        }
    val description = stringResource(R.string.ds_tlp_description, label.removePrefix("TLP:"))
    Box(
        modifier
            .drawBehind { if (haloAlpha > 0f) drawHalo(color, haloAlpha) }
            .clip(shape)
            .background(TlpColors.TlpBlack)
            .border(1.dp, color.copy(alpha = 0.75f), shape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            textDecoration = if (tlp == Tlp.AmberStrict) TextDecoration.Underline else null,
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHalo(
    color: Color,
    alpha: Float,
) {
    val radius = size.maxDimension * 0.85f
    drawCircle(
        brush = Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), center = Offset(size.width / 2f, size.height / 2f), radius = radius),
        radius = radius,
    )
}

private const val GLOW_MS = 1800
