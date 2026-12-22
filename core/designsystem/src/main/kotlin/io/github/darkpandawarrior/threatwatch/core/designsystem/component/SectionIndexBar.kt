package io.github.darkpandawarrior.threatwatch.core.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.R
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion

/**
 * A jump list for one screen, drawn as text tabs so it does not read as a row of filters. [currentKey] is the
 * section now at the top: it is underlined and kept in view. The caller does the scrolling in [onJump] and reports
 * back which section is current. The end fades while there is more to scroll to.
 */
@Composable
fun SectionIndexBar(
    sections: List<ChipOption>,
    currentKey: String?,
    onJump: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    val bounds = remember { mutableStateMapOf<String?, Pair<Int, Int>>() } // key -> (x, width) in px
    val target = bounds[currentKey]
    val still = LocalReducedMotion.current
    LaunchedEffect(target) {
        target?.let { (x, w) ->
            val centred = (x - (scroll.viewportSize - w) / 2).coerceAtLeast(0)
            if (still) scroll.scrollTo(centred) else scroll.animateScrollTo(centred)
        }
    }
    val jumpLabel = stringResource(R.string.ds_jump_to_section)
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier
            // Its own layer, so the fade erases the tabs and not what is behind the bar.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                if (scroll.canScrollForward) {
                    val fade = FADE.toPx()
                    val rtl = layoutDirection == LayoutDirection.Rtl
                    val solid = if (rtl) fade else size.width - fade
                    val clear = if (rtl) 0f else size.width
                    drawRect(
                        Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = solid, endX = clear),
                        topLeft = Offset(minOf(solid, clear), 0f),
                        size = Size(fade, size.height),
                        blendMode = BlendMode.DstIn,
                    )
                }
            },
    ) {
        Row(Modifier.horizontalScroll(scroll).padding(horizontal = DesignTokens.Spacing.s)) {
            sections.forEach { section ->
                val selected = section.key == currentKey
                Box(
                    Modifier
                        .onGloballyPositioned { bounds[section.key] = it.positionInParent().x.toInt() to it.size.width }
                        .defaultMinSize(minWidth = TARGET, minHeight = TARGET)
                        .clickable(role = Role.Tab, onClickLabel = jumpLabel) { onJump(section.key) }
                        .semantics { this.selected = selected }
                        .padding(horizontal = DesignTokens.Spacing.s),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        section.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier =
                            Modifier
                                .drawBehind {
                                    if (selected) {
                                        val line = UNDERLINE.toPx()
                                        drawRect(accent, topLeft = Offset(0f, size.height - line), size = Size(size.width, line))
                                    }
                                }.padding(bottom = DesignTokens.Spacing.xs),
                    )
                }
            }
        }
    }
}

private val TARGET = 48.dp
private val UNDERLINE = 2.dp
private val FADE = 32.dp
