package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.motionEffectsSpring
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.motionSpatialSpring

/** One selectable entry: [key] is what the caller filters on (null means "all"), [label] is what is shown. */
data class ChipOption(val key: String?, val label: String)

/**
 * A horizontally scrolling single-select chip row. One pill slides (spring) behind whichever chip is
 * selected instead of each chip flipping on its own, and the row scrolls the selection into view (without
 * animating under reduced motion). [onClickLabel] names the tap for TalkBack when it does more than select.
 */
@Composable
fun SectionChipRow(
    options: List<ChipOption>,
    selectedKey: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
    onClickLabel: String? = null,
) {
    val scroll = rememberScrollState()
    val bounds = remember { mutableStateMapOf<String?, Pair<Int, Int>>() } // key -> (x, width) in px
    val density = LocalDensity.current
    val target = bounds[selectedKey]
    val spatial = motionSpatialSpring<Dp>()
    val pillX by animateDpAsState(with(density) { (target?.first ?: 0).toDp() }, spatial, label = "chipPillX")
    val pillW by animateDpAsState(with(density) { (target?.second ?: 0).toDp() }, spatial, label = "chipPillW")
    var chipHeight by remember { mutableStateOf(0) } // px, the same for every chip
    val still = LocalReducedMotion.current
    LaunchedEffect(target) {
        target?.let { (x, w) ->
            val centred = (x - (scroll.viewportSize - w) / 2).coerceAtLeast(0)
            if (still) scroll.scrollTo(centred) else scroll.animateScrollTo(centred)
        }
    }
    Box(modifier.horizontalScroll(scroll).padding(horizontal = DesignTokens.Spacing.screen)) {
        if (target != null) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = pillX)
                    .width(pillW)
                    .height(with(density) { chipHeight.toDp() })
                    .background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.large),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
            options.forEach { option ->
                val selected = option.key == selectedKey
                val color by animateColorAsState(
                    if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    motionEffectsSpring(),
                    label = "chipText",
                )
                Box(
                    Modifier
                        .onGloballyPositioned { bounds[option.key] = it.positionInParent().x.toInt() to it.size.width }
                        .minimumInteractiveComponentSize()
                        .clickable(role = Role.Tab, onClickLabel = onClickLabel) { onSelect(option.key) }
                        .semantics { this.selected = selected },
                    contentAlignment = Alignment.Center,
                ) {
                    // Unselected chips carry an outline (the FilterChip look) so they read as chips, not bare words;
                    // the selected one is the sliding pill behind it.
                    Box(
                        Modifier
                            .heightIn(min = CHIP_MIN_HEIGHT)
                            .onSizeChanged { chipHeight = it.height }
                            .then(if (selected) Modifier else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large))
                            .padding(horizontal = DesignTokens.Spacing.l),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(option.label, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1)
                    }
                }
            }
        }
    }
}

private val CHIP_MIN_HEIGHT = 36.dp
