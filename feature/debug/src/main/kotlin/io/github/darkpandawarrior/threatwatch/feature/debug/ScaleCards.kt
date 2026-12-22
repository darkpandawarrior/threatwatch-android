package io.github.darkpandawarrior.threatwatch.feature.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionCard
import io.github.darkpandawarrior.threatwatch.core.network.BackendConfig
import java.text.NumberFormat

/** How many stories and subscriptions the fake server holds. */
@Composable
internal fun DataSizeCard(
    config: BackendConfig,
    onSize: (stories: Int, subscriptions: Int) -> Unit,
) {
    SectionCard(title = stringResource(R.string.debug_data_size)) {
        val number = NumberFormat.getIntegerInstance()
        Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
            Text(stringResource(R.string.debug_data_stories), style = MaterialTheme.typography.labelLarge)
            ConnectedChoice(
                options = BackendConfig.STORY_COUNTS,
                selected = config.storyCount,
                label = { number.format(it) },
                onSelect = { onSize(it, config.subscriptionCount) },
            )
            Text(
                stringResource(R.string.debug_data_subscriptions),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = DesignTokens.Spacing.s),
            )
            ConnectedChoice(
                options = BackendConfig.SUBSCRIPTION_COUNTS,
                selected = config.subscriptionCount,
                label = { number.format(it) },
                onSelect = { onSize(config.storyCount, it) },
            )
            Text(
                stringResource(R.string.debug_data_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Plays the seeded random walk and says what came of it. */
@Composable
internal fun StressCard(
    state: StressState,
    onRun: (seed: Long?) -> Unit,
) {
    var seed by rememberSaveable { mutableStateOf("") }
    val running = state is StressState.Running
    SectionCard(title = stringResource(R.string.debug_stress)) {
        Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
            Text(stringResource(R.string.debug_stress_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = seed,
                onValueChange = { text -> seed = text.filter(Char::isDigit).take(SEED_DIGITS) },
                label = { Text(stringResource(R.string.debug_stress_seed)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = { onRun(seed.toLongOrNull()) }, enabled = !running, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.debug_stress_run))
            }
            when (state) {
                StressState.Idle -> Unit
                is StressState.Running -> {
                    LinearProgressIndicator(progress = { state.step.toFloat() / state.steps }, modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.debug_stress_running, state.seed.toString(), state.step, state.steps), style = MaterialTheme.typography.bodyMedium)
                }
                is StressState.Done -> {
                    val report = state.report
                    Text(
                        if (report.passed) {
                            stringResource(R.string.debug_stress_passed, report.seed.toString(), report.steps, report.errors)
                        } else {
                            stringResource(R.string.debug_stress_failed, report.seed.toString(), report.problems.take(3).joinToString("; "))
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = if (report.passed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        }
    }
}

private const val SEED_DIGITS = 18
