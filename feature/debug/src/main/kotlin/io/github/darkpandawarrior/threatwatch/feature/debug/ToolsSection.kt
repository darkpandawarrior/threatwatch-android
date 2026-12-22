package io.github.darkpandawarrior.threatwatch.feature.debug

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.darkpandawarrior.threatwatch.core.data.push.ThreatWatchChannels
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionCard
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StatusPill
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.StatusTone
import io.github.darkpandawarrior.threatwatch.core.designsystem.permission.NotificationPermissionState
import io.github.darkpandawarrior.threatwatch.core.designsystem.permission.notificationSettingsIntent
import io.github.darkpandawarrior.threatwatch.core.designsystem.permission.rememberNotificationPermissionState
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.ChaosMonkey
import io.github.darkpandawarrior.threatwatch.core.network.BackendConfig
import io.github.darkpandawarrior.threatwatch.core.network.FailureMode
import io.github.darkpandawarrior.threatwatch.core.network.FailureScope

/** Everything the Tools page can ask for, so the page has no ViewModel dependency of its own. */
class DebugActions(
    val setLatency: (Long) -> Unit,
    val setFailureMode: (FailureMode) -> Unit,
    val setFailureScope: (FailureScope) -> Unit,
    val expireToken: () -> Unit,
    val publishStory: () -> Unit,
    val signIn: () -> Unit,
    val signOut: () -> Unit,
    val fireSeededPush: () -> Unit,
    val recordNonFatal: () -> Unit,
    val forceCrash: () -> Unit,
    val setScreenProtection: (Boolean) -> Unit,
    val applyPreset: (ScenarioPreset) -> Unit,
    val fireExpiredWindowPush: () -> Unit,
    val sendPush: (PushDraft) -> Unit,
    val lastStatus: () -> Int?,
    val setDataSize: (stories: Int, subscriptions: Int) -> Unit = { _, _ -> },
    val runStress: (seed: Long?) -> Unit = {},
)

@Composable
fun ToolsSection(
    state: DebugUiState,
    actions: DebugActions,
    notificationPermissionRequested: Boolean,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    stress: StressState = StressState.Idle,
) {
    val copier = rememberCopier()
    LazyColumn(
        modifier,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m),
    ) {
        // The gremlin is the "fault injection is on" indicator: it appears only while a failure mode is set.
        item(key = "chaos") {
            AnimatedVisibility(state.isFake && state.config.failureMode != FailureMode.None) {
                ChaosMonkey(description = stringResource(R.string.debug_chaos_description))
            }
        }
        item(key = "backend") { BackendCard(state, actions) }
        if (state.isFake) {
            item(key = "size") { DataSizeCard(state.config, actions.setDataSize) }
            item(key = "stress") { StressCard(stress, actions.runStress) }
        }
        item(key = "session") { SessionCard(state, actions) }
        item(key = "push") { PushCard(state, actions, copier, notificationPermissionRequested) }
        item(key = "composer") { ComposerCard(state, actions) }
        item(key = "security") { SecurityCard(state, actions) }
        item(key = "crash") { CrashCard(state, actions, copier) }
    }
}

@Composable
private fun BackendCard(
    state: DebugUiState,
    actions: DebugActions,
) {
    SectionCard(title = stringResource(R.string.debug_backend)) {
        if (!state.isFake) {
            Text(stringResource(R.string.debug_backend_live), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@SectionCard
        }
        Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.l)) {
            Button(onClick = actions.publishStory, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.debug_publish_story))
            }
            ScenarioChips(state.config, actions.applyPreset)
            Labelled(stringResource(R.string.debug_latency, state.config.latencyMs)) { latencyText ->
                Slider(
                    value = state.config.latencyMs.toFloat(),
                    onValueChange = { actions.setLatency((it / LATENCY_STEP).toLong() * LATENCY_STEP) },
                    valueRange = 0f..3_000f,
                    steps = 29,
                    modifier = Modifier.semantics { contentDescription = latencyText },
                )
            }
            Labelled(stringResource(R.string.debug_failure_mode)) {
                ConnectedChoice(
                    options = FailureMode.entries,
                    selected = state.config.failureMode,
                    label = { it.label() },
                    onSelect = actions.setFailureMode,
                )
            }
            Labelled(stringResource(R.string.debug_scope)) {
                ConnectedChoice(
                    options = FailureScope.entries,
                    selected = state.config.failureScope,
                    label = { stringResource(if (it == FailureScope.Once) R.string.debug_scope_once else R.string.debug_scope_always) },
                    onSelect = actions.setFailureScope,
                )
            }
            OutlinedButton(onClick = actions.expireToken, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.debug_expire_token)) }
        }
    }
}

/** A control under its label. */
@Composable
private fun Labelled(
    label: String,
    control: @Composable (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        control(label)
    }
}

@Composable
private fun ScenarioChips(
    config: BackendConfig,
    onApply: (ScenarioPreset) -> Unit,
) {
    Labelled(stringResource(R.string.debug_scenarios)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
        ) {
            ScenarioPreset.entries.forEach { preset ->
                FilterChip(
                    selected = preset.isActive(config),
                    onClick = { onApply(preset) },
                    label = { Text(stringResource(preset.labelRes)) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
    }
}

private val ScenarioPreset.labelRes: Int
    get() =
        when (this) {
            ScenarioPreset.Normal -> R.string.debug_scenario_normal
            ScenarioPreset.Offline -> R.string.debug_scenario_offline
            ScenarioPreset.Slow -> R.string.debug_scenario_slow
            ScenarioPreset.ServerErrors -> R.string.debug_scenario_server_errors
            ScenarioPreset.ExpiredToken -> R.string.debug_scenario_expired_token
        }

@Composable
private fun FailureMode.label(): String =
    stringResource(
        when (this) {
            FailureMode.None -> R.string.debug_mode_none
            FailureMode.Unauthorized -> R.string.debug_mode_401
            FailureMode.ServerError -> R.string.debug_mode_500
            FailureMode.Timeout -> R.string.debug_mode_timeout
            FailureMode.Offline -> R.string.debug_mode_offline
        },
    )

@Composable
private fun SessionCard(
    state: DebugUiState,
    actions: DebugActions,
) {
    SectionCard(title = stringResource(R.string.debug_session)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m)) {
            StatusPill(
                stringResource(if (state.signedIn) R.string.debug_signed_in else R.string.debug_signed_out),
                if (state.signedIn) StatusTone.Success else StatusTone.Neutral,
            )
            if (state.signedIn) {
                FilledTonalButton(onClick = actions.signOut, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.debug_sign_out)) }
            } else {
                Button(onClick = actions.signIn, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.debug_sign_in)) }
            }
        }
    }
}

@Composable
private fun PushCard(
    state: DebugUiState,
    actions: DebugActions,
    copier: Copier,
    permissionRequested: Boolean,
) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val permission = rememberNotificationPermissionState(permissionRequested, ThreatWatchChannels.ALERTS, refresh)
    val registration =
        when {
            state.push.latestToken == null -> stringResource(R.string.debug_no_token) to StatusTone.Neutral
            state.push.isPending -> stringResource(R.string.debug_pending) to StatusTone.Warning
            else -> stringResource(R.string.debug_registered) to StatusTone.Success
        }
    SectionCard(title = stringResource(R.string.debug_push), trailingAction = { StatusPill(registration.first, registration.second) }) {
        CopyRow(stringResource(R.string.debug_fcm_token), state.push.latestToken, copier, sensitive = true)
        Spacer(Modifier.height(DesignTokens.Spacing.s))
        CopyRow(stringResource(R.string.debug_device_id), state.push.deviceId, copier, sensitive = false)
        val permissionLabel =
            stringResource(
                when (permission) {
                    NotificationPermissionState.Granted -> R.string.debug_perm_granted
                    NotificationPermissionState.CanAsk -> R.string.debug_perm_can_ask
                    NotificationPermissionState.ShowRationale -> R.string.debug_perm_rationale
                    NotificationPermissionState.PermanentlyDenied -> R.string.debug_perm_denied
                },
            )
        // Wraps the button under the text when large fonts leave no room beside it.
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.debug_notifications, permissionLabel), style = MaterialTheme.typography.bodyMedium)
            TextButton(
                onClick = { context.startActivity(notificationSettingsIntent(context, ThreatWatchChannels.ALERTS)) },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.debug_open_settings)) }
        }
        Button(onClick = actions.fireSeededPush, enabled = state.canFireSeededPush, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.debug_fire_seeded))
        }
        OutlinedButton(onClick = actions.fireExpiredWindowPush, modifier = Modifier.fillMaxWidth().padding(top = DesignTokens.Spacing.s).heightIn(min = 48.dp)) {
            Text(stringResource(R.string.debug_fire_expired))
        }
        if (!state.canFireSeededPush) {
            Text(stringResource(R.string.debug_fire_seeded_live), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ComposerCard(
    state: DebugUiState,
    actions: DebugActions,
) {
    val seed = state.seededPush
    var subscriptionId by rememberSaveable { mutableStateOf(seed?.subscriptionId.orEmpty()) }
    var windowId by rememberSaveable { mutableStateOf(seed?.windowId.orEmpty()) }
    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var matched by rememberSaveable { mutableStateOf("") }
    val draft = PushDraft(subscriptionId, windowId, title, body, matched)
    SectionCard(title = stringResource(R.string.debug_composer)) {
        IdField(R.string.debug_composer_subscription, subscriptionId) { subscriptionId = it }
        Spacer(Modifier.height(DesignTokens.Spacing.s))
        IdField(R.string.debug_composer_window, windowId) { windowId = it }
        Spacer(Modifier.height(DesignTokens.Spacing.s))
        ComposerField(R.string.debug_composer_title, title) { title = it }
        Spacer(Modifier.height(DesignTokens.Spacing.s))
        ComposerField(R.string.debug_composer_body, body) { body = it }
        Spacer(Modifier.height(DesignTokens.Spacing.s))
        ComposerField(R.string.debug_composer_count, matched, KeyboardType.Number) { matched = it.filter(Char::isDigit).take(4) }
        Button(onClick = { actions.sendPush(draft) }, enabled = draft.isSendable, modifier = Modifier.fillMaxWidth().padding(top = DesignTokens.Spacing.s).heightIn(min = 48.dp)) {
            Text(stringResource(R.string.debug_composer_send))
        }
    }
}

@Composable
private fun IdField(
    label: Int,
    value: String,
    onChange: (String) -> Unit,
) {
    val invalid = !isAlertId(value)
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        isError = invalid,
        supportingText = if (invalid) ({ Text(stringResource(R.string.debug_composer_bad_id)) }) else null,
        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ComposerField(
    label: Int,
    value: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun CopyRow(
    label: String,
    value: String?,
    copier: Copier,
    sensitive: Boolean,
) {
    val copy = stringResource(R.string.debug_copy)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value?.let(::abbreviate) ?: stringResource(R.string.debug_none), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
        }
        TextButton(
            onClick = { value?.let { copier.copy(label, it, sensitive) } },
            enabled = value != null,
            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "$copy $label" },
        ) { Text(copy) }
    }
}

/** First and last characters only: enough to recognise a token on screen, not enough to read one over a shoulder. */
internal fun abbreviate(value: String): String = if (value.length <= 16) value else value.take(8) + "..." + value.takeLast(6)

@Composable
private fun SecurityCard(
    state: DebugUiState,
    actions: DebugActions,
) {
    SectionCard(title = stringResource(R.string.debug_security)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.m)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.debug_screen_protection), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.debug_screen_protection_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = state.screenProtection, onCheckedChange = actions.setScreenProtection)
        }
    }
}

@Composable
private fun CrashCard(
    state: DebugUiState,
    actions: DebugActions,
    copier: Copier,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    SectionCard(title = stringResource(R.string.debug_crash)) {
        CopyRow(stringResource(R.string.debug_install_id), state.installId, copier, sensitive = false)
        val context = LocalContext.current
        val diagnosticsLabel = stringResource(R.string.debug_diagnostics)
        OutlinedButton(
            onClick = { copier.copy(diagnosticsLabel, diagnostics(context, state.isFake, actions.lastStatus()), sensitive = false) },
            modifier = Modifier.fillMaxWidth().padding(bottom = DesignTokens.Spacing.s).heightIn(min = 48.dp),
        ) { Text(diagnosticsLabel) }
        Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s)) {
            OutlinedButton(onClick = actions.recordNonFatal, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(stringResource(R.string.debug_non_fatal)) }
            Button(
                onClick = { confirming = true },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.debug_force_crash)) }
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.debug_crash_title)) },
            text = { Text(stringResource(R.string.debug_crash_body)) },
            confirmButton = {
                TextButton(onClick = { confirming = false; actions.forceCrash() }) { Text(stringResource(R.string.debug_crash_confirm)) }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.debug_cancel)) } },
        )
    }
}

private const val LATENCY_STEP = 100
