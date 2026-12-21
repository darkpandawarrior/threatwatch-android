package io.github.darkpandawarrior.threatwatch.core.designsystem.motion

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import java.text.NumberFormat

/**
 * A number whose changed digits roll vertically (up when the value grows, down when it shrinks).
 * Reads as one number to TalkBack. Under reduced motion it is plain text.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun AnimatedCounter(
    count: Int,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    reducedMotion: Boolean = LocalReducedMotion.current,
) {
    val text = NumberFormat.getIntegerInstance().format(count)
    if (reducedMotion) {
        Text(text, modifier, style = style)
        return
    }
    Row(modifier.semantics(mergeDescendants = true) { contentDescription = text }) {
        text.forEach { char ->
            // Each character animates only when it changes; separators and unchanged digits stay put.
            AnimatedContent(
                targetState = char,
                transitionSpec = {
                    val up = targetState > initialState
                    (slideInVertically(spring()) { if (up) it else -it } + fadeIn()) togetherWith
                        (slideOutVertically(spring()) { if (up) -it else it } + fadeOut()) using
                        SizeTransform(clip = false)
                },
                label = "counterDigit",
            ) { c -> Text(c.toString(), style = style) }
        }
    }
}
