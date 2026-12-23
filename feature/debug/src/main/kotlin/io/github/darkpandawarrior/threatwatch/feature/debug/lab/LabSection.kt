package io.github.darkpandawarrior.threatwatch.feature.debug.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StatusPill
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StatusTone
import io.github.darkpandawarrior.threatwatch.feature.debug.R

/** The first page of the debug console: pick an attack and watch the app answer it. */
@Composable
internal fun LabSection(
    state: LabState,
    onRun: (String) -> Unit,
    onRunAll: () -> Unit,
    onStop: () -> Unit,
    onCopyReport: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier, contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m)) {
        item(key = "arena") { Scoreboard(state) }
        items(state.cards, key = { it.info.id }) { card ->
            AttackCard(card, number = state.cards.indexOf(card) + 1, busy = state.running, onRun = { onRun(card.info.id) }, onStop = onStop)
        }
        item(key = "gets-through") { GetsThrough() }
        item(key = "everything") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
            ) {
                val button = Modifier.heightIn(min = 48.dp)
                if (state.running) {
                    OutlinedButton(onClick = onStop, modifier = button) { Text(stringResource(R.string.lab_stop)) }
                } else {
                    Button(onClick = onRunAll, modifier = button) { Text(stringResource(R.string.lab_everything)) }
                }
                OutlinedButton(onClick = onCopyReport, enabled = !state.running && state.cards.any { it.verdict != null }, modifier = button) {
                    Text(stringResource(R.string.lab_copy_report))
                }
            }
        }
    }
}

@Composable
private fun Scoreboard(state: LabState) {
    val held = state.count(AttackOutcome.Held)
    val through = state.count(AttackOutcome.GotThrough)
    val untested = state.count(AttackOutcome.NotTested)
    val score = stringResource(R.string.lab_score, held, through, untested)
    val shots = stringResource(R.string.lab_score_shots, state.bounced, state.landed, state.waiting)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
        Text(stringResource(R.string.lab_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Arena(
            bounced = state.bounced,
            landed = state.landed,
            waiting = state.cards.filter { it.running }.sumOf { it.waiting },
            running = state.running,
            lost = through > 0,
            allHeld = held > 0 && held == state.cards.size,
            description = stringResource(R.string.lab_arena_description, shots, score),
        )
        // Said once when it changes, not for every shot: the score moves only when a run ends.
        Text(score, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium)
        Text(shots, style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AttackCard(
    card: CardState,
    number: Int,
    busy: Boolean,
    onRun: () -> Unit,
    onStop: () -> Unit,
) {
    val info = card.info
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(DesignTokens.Spacing.l), verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
            Text(
                stringResource(R.string.lab_title, number, info.title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(info.does, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                val button = Modifier.heightIn(min = 48.dp)
                when {
                    card.running -> OutlinedButton(onClick = onStop, modifier = button) { Text(stringResource(R.string.lab_stop)) }
                    card.verdict == null -> Button(onClick = onRun, enabled = !busy, modifier = button) { Text(stringResource(R.string.lab_launch)) }
                    else -> FilledTonalButton(onClick = onRun, enabled = !busy, modifier = button) { Text(stringResource(R.string.lab_again)) }
                }
                card.verdict?.let { Outcome(it) }
                if (card.running) StatusPill(stringResource(R.string.lab_running), StatusTone.Info)
            }
            if (card.shots > 0) {
                Text(
                    if (card.verdict != null && card.waiting > 0) {
                        stringResource(R.string.lab_counter_together, card.shots)
                    } else {
                        stringResource(R.string.lab_counter, card.shots, card.bounced, card.landed)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                )
            }
            card.verdict?.let { Measured(card, it) }
        }
    }
}

@Composable
private fun Measured(
    card: CardState,
    verdict: Verdict,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
    ) {
        verdict.facts.forEach { fact ->
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(fact.value, style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Monospace)
                Text(fact.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    verdict.note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    Text(
        stringResource(if (verdict.outcome == AttackOutcome.Held) R.string.lab_why_held else R.string.lab_the_defence),
        modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
    Text(card.info.why, style = MaterialTheme.typography.bodySmall)
    Text(
        stringResource(R.string.lab_evidence, card.info.defence, card.info.test),
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** A word, not only a colour. */
@Composable
private fun Outcome(verdict: Verdict) {
    when (verdict.outcome) {
        AttackOutcome.Held -> StatusPill(stringResource(R.string.lab_held), StatusTone.Success)
        AttackOutcome.GotThrough ->
            if (verdict.byChoice) {
                StatusPill(stringResource(R.string.lab_by_choice), StatusTone.Warning)
            } else {
                StatusPill(stringResource(R.string.lab_got_through), StatusTone.Danger)
            }
        AttackOutcome.NotTested -> StatusPill(stringResource(R.string.lab_not_tested), StatusTone.Neutral)
    }
}

/** What the app does not stop, from SECURITY.md, shown without a tap. These rows are written, not measured. */
@Composable
private fun GetsThrough() {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(DesignTokens.Spacing.l), verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m)) {
            Text(
                stringResource(R.string.lab_gets_through),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            val open = stringArrayResource(R.array.lab_open_threats)
            val stops = stringArrayResource(R.array.lab_open_stops)
            open.zip(stops).forEach { (threat, stop) ->
                Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
                    StatusPill(stringResource(R.string.lab_known_gap), StatusTone.Neutral)
                    Text(threat, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        stringResource(R.string.lab_would_stop, stop),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
