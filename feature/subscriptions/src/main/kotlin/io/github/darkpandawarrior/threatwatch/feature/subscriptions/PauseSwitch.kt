package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.motionEffectsSpring
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion

/**
 * The pause switch. ON means the subscription is active. It draws what the user last asked for (the caller passes
 * `PauseUiState.desired`), so a tap lands at once; while a request is in flight a small ring spins beside it, and
 * TalkBack hears "Syncing". The thumb carries a tick when active (state is never colour alone). 48dp target comes
 * from the Switch itself.
 */
@Composable
fun PauseSwitch(
    paused: Boolean,
    syncing: Boolean,
    name: String,
    onPausedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduced = LocalReducedMotion.current
    val active = stringResource(R.string.subs_state_active)
    val pausedText = stringResource(R.string.subs_state_paused)
    val syncingText = stringResource(R.string.subs_state_syncing, if (paused) pausedText else active)
    val label = stringResource(R.string.subs_switch_label, name)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        AnimatedVisibility(
            visible = syncing,
            enter = if (reduced) fadeIn(motionEffectsSpring(true)) else fadeIn() + scaleIn(),
            exit = if (reduced) fadeOut(motionEffectsSpring(true)) else fadeOut() + scaleOut(),
        ) {
            CircularProgressIndicator(Modifier.padding(end = DesignTokens.Spacing.s).size(16.dp), strokeWidth = 2.dp)
        }
        Switch(
            checked = !paused,
            onCheckedChange = { onPausedChange(!it) },
            modifier =
                Modifier.semantics {
                    contentDescription = label
                    stateDescription = if (syncing) syncingText else if (paused) pausedText else active
                },
            thumbContent =
                if (!paused) {
                    { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(DesignTokens.Size.iconInline)) }
                } else {
                    null
                },
        )
    }
}
