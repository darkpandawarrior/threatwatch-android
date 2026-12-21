package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.clearAndSetSemantics
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.shimmer

/**
 * A placeholder block painted in `surfaceContainerHigh` with the shared [shimmer] sweep (flat under
 * reduced motion). Decorative: hidden from accessibility, so describe a group of skeletons on the
 * container instead.
 */
@Composable
fun SkeletonBlock(
    modifier: Modifier = Modifier,
    shape: Shape = DesignTokens.Shape.chip,
) {
    Box(
        modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .shimmer()
            .clearAndSetSemantics { },
    )
}
