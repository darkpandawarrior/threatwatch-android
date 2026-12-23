package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.annotation.StringRes
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpIconButton
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.HelpItem
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionCard
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SkeletonBlock
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.SharedScopes
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.containerBounds
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.ScreenState
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.ScreenStateContent
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.isOffline
import io.github.darkpandawarrior.threatwatch.core.designsystem.state.userMessage
import io.github.darkpandawarrior.threatwatch.core.domain.CadenceField
import io.github.darkpandawarrior.threatwatch.core.domain.DraftError
import io.github.darkpandawarrior.threatwatch.core.domain.insight.LeftOut
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FeedFilters
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.FilterOption
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant
import java.time.ZoneId

/** Hilt entry point of the editor. [onClose] leaves it (after a save, or Back). */
@Composable
fun SubscriptionEditorDestination(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    scopes: SharedScopes? = null,
    onOpenFiltered: (FeedFilters) -> Unit = {},
    onCreated: (String) -> Unit = { onClose() },
    onOpenSubscriptions: () -> Unit = onClose,
    viewModel: SubscriptionEditorViewModel = hiltViewModel(),
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val now by viewModel.now.collectAsStateWithLifecycle()
    val estimate by viewModel.estimate.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                EditorEvent.Saved -> onClose()
                is EditorEvent.Created -> onCreated(event.id)
                is EditorEvent.Failed -> {
                    val validation = event.error as? DataError.Validation
                    // A save given up on may still have reached the server, and the reader needs to know that.
                    val unsure = context.getString(R.string.subs_save_timeout).takeIf { event.error == DataError.Network.Timeout }
                    snackbar.showSnackbar(validation?.message ?: unsure ?: event.error.message(context))
                }
            }
        }
    }
    val cadence =
        remember(viewModel) {
            CadenceActions(
                onKind = viewModel::onKindChange,
                onMinute = viewModel::onMinuteChange,
                onTime = viewModel::onTimeChange,
                onDay = viewModel::onDayOfWeekChange,
                onDayOfMonth = viewModel::onDayOfMonthChange,
                onMonth = viewModel::onMonthChange,
            )
        }
    SubscriptionEditorScreen(
        ui = ui,
        now = now,
        snackbar = snackbar,
        cadence = cadence,
        optionsOf = { viewModel.options.getValue(it) },
        queryOf = viewModel::query,
        onBack = onClose,
        onNameChange = viewModel::onNameChange,
        onTimezoneChange = viewModel::onTimezoneChange,
        onToggleOption = viewModel::onToggleOption,
        onRemoveValue = viewModel::onRemoveValue,
        onQueryChange = viewModel::onQueryChange,
        onRetryOptions = viewModel::onRetryOptions,
        onRetryLoad = viewModel::loadOriginal,
        onSave = viewModel::save,
        modifier = modifier,
        scopes = scopes,
        estimate = estimate,
        onRetryEstimate = viewModel::onRetryEstimate,
        onOpenFiltered = onOpenFiltered,
        onOpenSubscriptions = onOpenSubscriptions,
    )
}

/** A [DataError] in words, for the places a composable is not on the stack (a LaunchedEffect). */
internal fun DataError.message(context: android.content.Context): String =
    if (this is DataError.Network.Server) {
        context.getString(io.github.darkpandawarrior.threatwatch.core.designsystem.R.string.ds_error_server, code)
    } else {
        context.getString(messageId())
    }

@StringRes
private fun DataError.messageId(): Int =
    when (this) {
        DataError.Network.NoConnection -> io.github.darkpandawarrior.threatwatch.core.designsystem.R.string.ds_error_offline
        DataError.Network.Timeout -> io.github.darkpandawarrior.threatwatch.core.designsystem.R.string.ds_error_timeout
        is DataError.Network.Server -> io.github.darkpandawarrior.threatwatch.core.designsystem.R.string.ds_error_generic
        DataError.Network.Unauthorized -> io.github.darkpandawarrior.threatwatch.core.designsystem.R.string.ds_error_unauthorized
        DataError.Network.Unknown -> io.github.darkpandawarrior.threatwatch.core.designsystem.R.string.ds_error_generic
        DataError.NotFound -> io.github.darkpandawarrior.threatwatch.core.designsystem.R.string.ds_error_not_found
        is DataError.Validation -> io.github.darkpandawarrior.threatwatch.core.designsystem.R.string.ds_error_generic
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionEditorScreen(
    ui: EditorUiState,
    now: Instant,
    snackbar: SnackbarHostState,
    cadence: CadenceActions,
    optionsOf: (FilterField) -> StateFlow<OptionsState>,
    queryOf: (FilterField) -> StateFlow<String>,
    onBack: () -> Unit,
    onNameChange: (String) -> Unit,
    onTimezoneChange: (String) -> Unit,
    onToggleOption: (FilterField, FilterOption) -> Unit,
    onRemoveValue: (FilterField, String) -> Unit,
    onQueryChange: (FilterField, String) -> Unit,
    onRetryOptions: (FilterField) -> Unit,
    onRetryLoad: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    scopes: SharedScopes? = null,
    estimate: EstimateState = EstimateState.Hidden,
    onRetryEstimate: () -> Unit = {},
    onOpenFiltered: (FeedFilters) -> Unit = {},
    onOpenSubscriptions: () -> Unit = {},
) {
    val gone = (ui.load as? EditorLoad.Failed)?.error == DataError.NotFound
    // Back and the bar's arrow ask first when there is something to lose, and leave at once when there is not.
    var asking by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = ui.isDirty) { asking = true }
    // While a save is running, Back and the arrow are held: leaving would lose the answer, and a user who cannot
    // see whether it saved tries again. The wait is bounded by the network timeouts. Registered last, so it wins.
    BackHandler(enabled = ui.saving) {}
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.subs_discard_title)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        asking = false
                        onBack()
                    },
                ) { Text(stringResource(R.string.subs_discard)) }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.subs_keep_editing)) } },
        )
    }
    // The surface is the other end of the list's FAB shared bounds: the FAB grows into this screen.
    Surface(modifier.fillMaxSize().containerBounds(EDITOR_CONTAINER_KEY, scopes), color = MaterialTheme.colorScheme.background) {
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            stringResource(if (ui.isEdit) R.string.subs_editor_title_edit else R.string.subs_editor_title_new),
                            modifier = Modifier.semantics { heading() },
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { if (ui.isDirty) asking = true else onBack() }, enabled = !ui.saving) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.subs_back)) }
                    },
                    actions = {
                        HelpIconButton(
                            title = stringResource(R.string.subs_editor_help_title),
                            items =
                                listOf(
                                    HelpItem(stringResource(R.string.subs_editor_help_filters_heading), stringResource(R.string.subs_editor_help_filters_body)),
                                    HelpItem(stringResource(R.string.subs_editor_help_cadence_heading), stringResource(R.string.subs_editor_help_cadence_body)),
                                    HelpItem(stringResource(R.string.subs_editor_help_timezone_heading), stringResource(R.string.subs_editor_help_timezone_body)),
                                ),
                        )
                    },
                )
            },
            snackbarHost = { SnackbarHost(snackbar) },
            // Nothing can be saved to a subscription that is gone.
            bottomBar = { if (!gone) SaveBar(ui, onSave) },
        ) { inner ->
            val state: ScreenState<Unit> =
                when (val load = ui.load) {
                    EditorLoad.Loading -> ScreenState.Loading
                    is EditorLoad.Failed ->
                        when {
                            gone -> ScreenState.Empty
                            load.error.isOffline() -> ScreenState.NoNetwork
                            else -> ScreenState.Error(load.error.userMessage())
                        }
                    EditorLoad.Ready -> ScreenState.Content(Unit)
                }
            ScreenStateContent(
                state = state,
                modifier = Modifier.padding(inner).fillMaxSize(),
                onRetry = onRetryLoad,
                loading = { EditorSkeleton() },
                // As on the detail: it will not come back, so no retry.
                empty = { GoneSubscription(onOpenSubscriptions) },
            ) {
                EditorForm(
                    ui = ui,
                    now = now,
                    cadence = cadence,
                    optionsOf = optionsOf,
                    queryOf = queryOf,
                    onNameChange = onNameChange,
                    onTimezoneChange = onTimezoneChange,
                    onToggleOption = onToggleOption,
                    onRemoveValue = onRemoveValue,
                    onQueryChange = onQueryChange,
                    onRetryOptions = onRetryOptions,
                    estimate = estimate,
                    onRetryEstimate = onRetryEstimate,
                    onOpenFiltered = onOpenFiltered,
                )
            }
        }
    }
}

@Composable
private fun SaveBar(
    ui: EditorUiState,
    onSave: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = DesignTokens.Spacing.xs) {
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(DesignTokens.Spacing.l),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(onClick = onSave, enabled = ui.canSave, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                if (ui.saving) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Text(stringResource(R.string.subs_saving), modifier = Modifier.padding(start = DesignTokens.Spacing.s))
                } else {
                    Text(stringResource(if (ui.isEdit) R.string.subs_save_changes else R.string.subs_create))
                }
            }
        }
    }
}

@Composable
private fun EditorSkeleton() {
    val description = stringResource(R.string.subs_editor_loading)
    Column(
        Modifier.fillMaxSize().padding(DesignTokens.Spacing.screen).semantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.l),
    ) {
        SkeletonBlock(Modifier.fillMaxWidth().height(56.dp))
        SkeletonBlock(Modifier.fillMaxWidth().height(120.dp))
        SkeletonBlock(Modifier.fillMaxWidth().height(160.dp))
    }
}

@Composable
private fun EditorForm(
    ui: EditorUiState,
    now: Instant,
    cadence: CadenceActions,
    optionsOf: (FilterField) -> StateFlow<OptionsState>,
    queryOf: (FilterField) -> StateFlow<String>,
    onNameChange: (String) -> Unit,
    onTimezoneChange: (String) -> Unit,
    onToggleOption: (FilterField, FilterOption) -> Unit,
    onRemoveValue: (FilterField, String) -> Unit,
    onQueryChange: (FilterField, String) -> Unit,
    onRetryOptions: (FilterField) -> Unit,
    estimate: EstimateState,
    onRetryEstimate: () -> Unit,
    onOpenFiltered: (FeedFilters) -> Unit,
) {
    val draft = ui.draft
    val domain = remember(draft) { draft.toDomain() }
    var pickerField by rememberSaveable { mutableStateOf<String?>(null) }
    var zoneOpen by rememberSaveable { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DesignTokens.Spacing.screen, vertical = DesignTokens.Spacing.s),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.l),
    ) {
        if (ui.leftOut.isNotEmpty()) {
            Text(
                stringResource(R.string.subs_left_out, ui.leftOut.map { it.words() }.joinToString()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        OutlinedTextField(
            value = draft.name,
            onValueChange = onNameChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.subs_name)) },
            singleLine = true,
            isError = EditorField.Name in ui.errors,
            supportingText = ui.errors[EditorField.Name]?.let { { Text(it.text()) } },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
        )

        SectionCard(title = stringResource(R.string.subs_filters), subtitle = stringResource(R.string.subs_filters_hint)) {
            Text(FilterField.Categories.label(), style = MaterialTheme.typography.labelLarge)
            CategoryChips(
                options = optionsOf(FilterField.Categories),
                selected = draft.selected(FilterField.Categories),
                onToggle = { onToggleOption(FilterField.Categories, it) },
                onRetry = { onRetryOptions(FilterField.Categories) },
                modifier = Modifier.padding(top = DesignTokens.Spacing.s),
                labelOf = { draft.labelOf(FilterField.Categories, it) },
            )
            FilterField.entries.filter { it != FilterField.Categories }.forEach { field ->
                // An empty field is one line ("Sectors   + Add"); only a field with chips needs the room.
                Column(Modifier.padding(top = if (draft.selected(field).isEmpty()) DesignTokens.Spacing.xs else DesignTokens.Spacing.m)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(field.label(), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        TextButton(onClick = { pickerField = field.wireName }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(DesignTokens.Size.iconInline))
                            Text(stringResource(R.string.subs_add_field, field.label()), modifier = Modifier.padding(start = DesignTokens.Spacing.xs))
                        }
                    }
                    SelectedValueChips(field, draft, onRemove = { onRemoveValue(field, it) })
                    if (field == FilterField.RansomwareFamilies && ui.unlistedName) {
                        Text(
                            stringResource(R.string.subs_unlisted_name),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            ui.errors[EditorField.Filters]?.let { ErrorLine(it.text()) }
        }

        SectionCard(title = stringResource(R.string.subs_cadence), subtitle = stringResource(R.string.subs_cadence_hint)) {
            CadenceEditor(domain, cadence)
            ui.errors[EditorField.Cadence]?.let { ErrorLine(it.text(), Modifier.padding(top = DesignTokens.Spacing.s)) }
        }

        SectionCard(title = stringResource(R.string.subs_timezone)) {
            val zone = remember(draft.timezone) { runCatching { ZoneId.of(draft.timezone) }.getOrDefault(ZoneId.of("UTC")) }
            TextButton(onClick = { zoneOpen = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(DesignTokens.Size.icon))
                Column(Modifier.weight(1f).padding(start = DesignTokens.Spacing.m)) {
                    Text(draft.timezone, style = MaterialTheme.typography.titleMedium)
                    Text(TimezoneCatalog.offsetLabel(zone, now), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            ui.errors[EditorField.Timezone]?.let { ErrorLine(it.text()) }
        }

        SummaryCard(domain, now) { EstimateSection(estimate, ui.isPaused, onRetryEstimate, onOpenFiltered) }
    }

    pickerField?.let { wire ->
        FilterField.fromWireName(wire)?.let { field ->
            FilterPickerSheet(
                field = field,
                query = queryOf(field),
                options = optionsOf(field),
                selected = draft.selected(field),
                onQueryChange = { onQueryChange(field, it) },
                onToggle = { onToggleOption(field, it) },
                onRetry = { onRetryOptions(field) },
                onDismiss = { pickerField = null },
            )
        }
    }
    if (zoneOpen) {
        TimezonePickerSheet(
            selectedId = draft.timezone,
            now = now,
            onSelect = {
                onTimezoneChange(it)
                zoneOpen = false
            },
            onDismiss = { zoneOpen = false },
        )
    }
}

/** The live card: what the cadence says in words and when it would next fire (an estimate). */
@Composable
private fun SummaryCard(
    draft: io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionDraft,
    now: Instant,
    below: @Composable () -> Unit,
) {
    val summary = editorSummary(draft, now)
    val reduced = LocalReducedMotion.current
    SectionCard(title = stringResource(R.string.subs_summary)) {
        AnimatedContent(
            targetState = summary,
            transitionSpec = {
                if (reduced) {
                    fadeIn(androidx.compose.animation.core.snap()) togetherWith fadeOut(androidx.compose.animation.core.snap())
                } else {
                    (slideInVertically { it / 3 } + fadeIn()) togetherWith (slideOutVertically { -it / 3 } + fadeOut()) using SizeTransform(clip = false)
                }
            },
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            label = "editorSummary",
        ) { s ->
            when (s) {
                is EditorSummary.Ready ->
                    Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
                        Text(s.cadence, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.subs_summary_next, s.next), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(stringResource(R.string.subs_summary_estimate), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                EditorSummary.AsPublished -> Text(stringResource(R.string.subs_as_published), style = MaterialTheme.typography.titleMedium)
                is EditorSummary.Incomplete ->
                    Text(
                        stringResource(R.string.subs_summary_missing, s.missing.map { it.cadenceFieldName() }.joinToString()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
            }
        }
        below()
    }
}

/** The word for a part of a list's filters that a subscription cannot hold. */
@Composable
private fun LeftOut.words(): String =
    stringResource(
        when (this) {
            LeftOut.Cve -> R.string.subs_left_cve
            LeftOut.Tlp -> R.string.subs_left_tlp
            LeftOut.Confidence -> R.string.subs_left_confidence
            LeftOut.Published -> R.string.subs_left_published
            LeftOut.SearchText -> R.string.subs_left_search
            LeftOut.Ransomware -> R.string.subs_left_ransomware
        },
    )

@Composable
private fun ErrorLine(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** The message for a field error: a rule in words, or the server's own sentence. */
@Composable
private fun FieldError.text(): String =
    when (this) {
        is FieldError.Server -> message
        is FieldError.Rule ->
            when (val e = error) {
                DraftError.NameBlank -> stringResource(R.string.subs_error_name)
                DraftError.NoFilter -> stringResource(R.string.subs_error_filters)
                is DraftError.MissingCadenceField -> stringResource(R.string.subs_error_cadence_missing, e.cadenceFieldName())
                is DraftError.CadenceFieldOutOfRange -> stringResource(R.string.subs_error_cadence_range, e.cadenceFieldName())
            }
    }

@Composable
private fun DraftError.cadenceFieldName(): String {
    val field =
        when (this) {
            is DraftError.MissingCadenceField -> field
            is DraftError.CadenceFieldOutOfRange -> field
            else -> return ""
        }
    return stringResource(
        when (field) {
            CadenceField.Minute -> R.string.subs_field_minute
            CadenceField.Time -> R.string.subs_field_time
            CadenceField.DayOfWeek -> R.string.subs_field_day_of_week
            CadenceField.DayOfMonth -> R.string.subs_field_day_of_month
            CadenceField.Month -> R.string.subs_field_month
        },
    )
}
