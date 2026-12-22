package io.github.darkpandawarrior.threatwatch.feature.debug

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionCard
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SkeletonBlock
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.AnimatedCounter
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.ExpressiveLoadingIndicator
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.MorphingFab
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.PulseDot
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.RadarPing
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.pressScale
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.staggeredEnter

/** Every animated design-system primitive on one scroll, live, so a regression or a reduced-motion bug is visible at a glance. */
@Composable
fun MotionSection(
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val reduced = LocalReducedMotion.current
    LazyColumn(modifier, contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m)) {
        item(key = "reduced") {
            Text(
                stringResource(R.string.debug_motion_reduced, stringResource(if (reduced) R.string.debug_on else R.string.debug_off)),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        item(key = "press") { SectionCard(title = stringResource(R.string.debug_motion_press)) { PressDemo() } }
        item(key = "shimmer") {
            SectionCard(title = stringResource(R.string.debug_motion_shimmer)) {
                SkeletonBlock(Modifier.fillMaxWidth().height(48.dp))
            }
        }
        item(key = "stagger") { SectionCard(title = stringResource(R.string.debug_motion_stagger)) { StaggerDemo() } }
        item(key = "counter") { SectionCard(title = stringResource(R.string.debug_motion_counter)) { CounterDemo() } }
        item(key = "live") {
            SectionCard(title = stringResource(R.string.debug_motion_live)) {
                Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
                    RadarPing(Modifier.fillMaxWidth().height(96.dp))
                    PulseDot(size = 14.dp)
                }
            }
        }
        item(key = "fab") { SectionCard(title = stringResource(R.string.debug_motion_fab)) { FabDemo() } }
        item(key = "loading") {
            SectionCard(title = stringResource(R.string.debug_motion_loading)) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { ExpressiveLoadingIndicator() }
            }
        }
        item(key = "group") { SectionCard(title = stringResource(R.string.debug_motion_group)) { GroupDemo() } }
    }
}

@Composable
private fun PressDemo() {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = {},
        interactionSource = interaction,
        modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).pressScale(interaction),
        shape = DesignTokens.Shape.card,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(Modifier.padding(DesignTokens.Spacing.l), contentAlignment = Alignment.CenterStart) {
            Text(stringResource(R.string.debug_motion_press_body), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun StaggerDemo() {
    var replay by remember { mutableIntStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
        // A new key gives each row fresh saved state, so the one-shot entrance plays again.
        key(replay) {
            repeat(4) { i ->
                Surface(Modifier.fillMaxWidth().staggeredEnter(i), shape = DesignTokens.Shape.chip, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Text(stringResource(R.string.debug_motion_item, i + 1), Modifier.padding(DesignTokens.Spacing.m))
                }
            }
        }
        OutlinedButton(onClick = { replay++ }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.debug_motion_replay)) }
    }
}

@Composable
private fun CounterDemo() {
    var count by rememberSaveable { mutableIntStateOf(41) }
    val minusLabel = stringResource(R.string.debug_motion_minus)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m)) {
        FilledTonalButton(onClick = { count = (count - 1).coerceAtLeast(0) }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(
                stringResource(R.string.debug_motion_minus_sign),
                modifier = Modifier.padding(horizontal = 4.dp).semantics { contentDescription = minusLabel },
            )
        }
        AnimatedCounter(count, style = MaterialTheme.typography.displaySmall)
        FilledTonalButton(onClick = { count++ }, modifier = Modifier.heightIn(min = 48.dp)) {
            androidx.compose.material3.Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.debug_motion_plus), modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun FabDemo() {
    var visible by rememberSaveable { mutableStateOf(true) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.l)) {
        Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
            MorphingFab(visible = visible, onClick = {}, icon = Icons.Filled.Notifications, contentDescription = stringResource(R.string.debug_motion_fab_description))
        }
        OutlinedButton(onClick = { visible = !visible }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.debug_motion_fab_toggle)) }
    }
}

@Composable
private fun GroupDemo() {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    ConnectedChoice(options = listOf(0, 1, 2), selected = selected, label = { stringResource(R.string.debug_motion_item, it + 1) }, onSelect = { selected = it })
}
