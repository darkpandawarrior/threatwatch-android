/*
 * Copyright 2021 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

// Adapted from compose-samples/Jetsnack/app/src/main/java/com/example/jetsnack/ui/home/cart/SwipeDismissItem.kt,
// changes: the row is hidden by the ViewModel (so undo works), not by this composable; swipe end-to-start only;
// `onDismiss` reports the delete; the red background grows and its bin pops with the swipe progress (still when
// motion is reduced); TalkBack gets a Delete action instead of a swipe.

package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.motionEffectsSpring
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.motionSpatialSpring

/**
 * Swipe a row to the left to delete it. The background reddens and the bin grows as the swipe passes the threshold;
 * past it, release hands the delete to [onDelete] (the row is then hidden by the ViewModel for its undo window).
 * A swipe short of the threshold springs back.
 */
@Composable
fun SwipeDeleteBox(
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reduced = LocalReducedMotion.current
    // Not rememberSwipeToDismissBoxState: that one is saveable, and a lazy list keeps the saved state of a row that
    // left it. An undone delete would come back already swiped away and delete itself again (found on the emulator).
    val threshold = SwipeToDismissBoxDefaults.positionalThreshold
    val state = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, threshold) }
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        enableDismissFromStartToEnd = false,
        onDismiss = { direction ->
            // No reset: the ViewModel hides the row, and a row that comes back (undo, failed commit) is a new item
            // with a fresh, settled swipe state (the state above is not saved across that).
            if (direction == SwipeToDismissBoxValue.EndToStart) onDelete()
        },
        backgroundContent = {
            val armed = state.targetValue == SwipeToDismissBoxValue.EndToStart
            val color by animateColorAsState(
                if (armed) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                animationSpec = motionEffectsSpring(reduced),
                label = "swipeBackground",
            )
            val scale by animateFloatAsState(
                if (armed) 1.25f else 0.9f,
                animationSpec = motionSpatialSpring(reduced),
                label = "swipeBin",
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(DesignTokens.Shape.card)
                    .clearAndSetSemantics { },
                contentAlignment = Alignment.CenterEnd,
            ) {
                Box(Modifier.fillMaxSize().background(color))
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = null,
                    tint = if (armed) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = DesignTokens.Spacing.xxl).graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
                )
            }
        },
        content = { content() },
    )
}
