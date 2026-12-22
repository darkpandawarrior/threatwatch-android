package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.darkpandawarrior.threatwatch.core.domain.DraftError
import io.github.darkpandawarrior.threatwatch.core.domain.InsightRepository
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionDraft
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.domain.diff
import io.github.darkpandawarrior.threatwatch.core.domain.insight.LeftOut
import io.github.darkpandawarrior.threatwatch.core.domain.insight.WatchSeed
import io.github.darkpandawarrior.threatwatch.core.domain.insight.decodeWatchSeed
import io.github.darkpandawarrior.threatwatch.core.domain.insight.planEstimate
import io.github.darkpandawarrior.threatwatch.core.domain.insight.toFilters
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.CadenceKind
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.FilterOption
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import io.github.darkpandawarrior.threatwatch.core.model.SubscriptionFilters
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject

/** The editor fields a message can attach to. */
enum class EditorField { Name, Filters, Cadence, Timezone }

/** Why a field is in error: a rule the draft breaks, or a message the server sent back. */
sealed interface FieldError {
    data class Rule(val error: DraftError) : FieldError

    data class Server(val message: String) : FieldError
}

sealed interface EditorLoad {
    /** Edit mode, waiting for the saved subscription. */
    data object Loading : EditorLoad

    data class Failed(val error: DataError) : EditorLoad

    data object Ready : EditorLoad
}

/** Everything the editor draws, derived from one state so it cannot disagree with itself. */
data class EditorUiState(
    val isEdit: Boolean,
    val load: EditorLoad,
    val draft: EditorDraft,
    /** Only the errors worth showing now: a field is judged after it was touched, or after a save attempt. */
    val errors: Map<EditorField, FieldError>,
    val saving: Boolean,
    val canSave: Boolean,
    /** The draft differs from what the editor opened with, so leaving would lose something. */
    val isDirty: Boolean = false,
    /** What the list this was filled in from was narrowed by that a subscription cannot hold. */
    val leftOut: List<LeftOut> = emptyList(),
    /** A malware name filled in from a story is not one the server offers. */
    val unlistedName: Boolean = false,
    val isPaused: Boolean = false,
)

sealed interface EditorEvent {
    /** Saved (or nothing to save): leave the editor. */
    data object Saved : EditorEvent

    /** A new subscription was saved: show it. */
    data class Created(val id: String) : EditorEvent

    /** A failure with no field to blame (offline, 5xx, a field the form does not know). */
    data class Failed(
        val error: DataError,
    ) : EditorEvent
}

/** The options of one filter field's lookup. */
sealed interface OptionsState {
    data object Loading : OptionsState

    data class Ready(
        val query: String,
        val options: List<FilterOption>,
    ) : OptionsState

    data class Failed(val error: DataError) : OptionsState
}

/**
 * Create or edit one subscription.
 *
 * Draft: an [EditorDraft], written to the [SavedStateHandle] as JSON on every edit, never before one, so a form
 * nobody touched is filled from the server again after process death. A draft already in the
 * handle ALWAYS wins: the late answer of `get(id)` only supplies the original (for diffing) and seeds the form
 * when there is no draft yet. A new subscription can start from a list's filters (the route's prefill); a
 * restored draft wins over that too.
 *
 * Estimate: each change of filter or schedule asks once, after a pause in the changes, for the recent stories
 * the draft would have matched, and replays the schedule over them. A late answer never replaces a newer one.
 *
 * Type-ahead per filter field: `query -> debounce(300) -> distinctUntilChanged -> flatMapLatest { lookup }`, so
 * keystrokes inside the window cost one call and an old slow answer can never replace a newer one. A failed
 * lookup is that field's own state with its own retry; it never blocks the form.
 *
 * Save: create sends the draft; edit sends only what changed ([diff]) and sends nothing when nothing did.
 * `is_paused` is NEVER in an editor PATCH: the draft's flag is forced to the original's before diffing.
 */
@HiltViewModel
class SubscriptionEditorViewModel
    @Inject
    constructor(
        private val repository: SubscriptionRepository,
        private val news: NewsRepository,
        private val savedState: SavedStateHandle,
        ticker: MinuteTicker,
        private val insights: InsightRepository,
        private val clock: Clock,
    ) : ViewModel() {
        private val id: String? = savedState.get<String>(SubscriptionEditorRoute.Args.ID)
        private val json = Json { ignoreUnknownKeys = true }
        private val prefill: WatchSeed? =
            if (id == null) savedState.get<String>(SubscriptionEditorRoute.Args.PREFILL)?.let(::decodeWatchSeed) else null

        // Navigation keeps a list argument as an array.
        private val leftOut: List<LeftOut> =
            savedState.get<Array<String>>(SubscriptionEditorRoute.Args.LEFT_OUT).orEmpty()
                .mapNotNull { name -> LeftOut.entries.firstOrNull { it.name == name } }

        private data class Core(
            val draft: EditorDraft,
            /** What the editor opened with; null until the subscription being edited has loaded. */
            val start: EditorDraft? = null,
            val original: Subscription? = null,
            /** Prefilled names the server's list does not have. */
            val unlisted: Set<String> = emptySet(),
            val load: EditorLoad,
            val touched: Set<EditorField> = emptySet(),
            val submitted: Boolean = false,
            val server: Map<EditorField, String> = emptyMap(),
            val saving: Boolean = false,
        )

        private val core: MutableStateFlow<Core>

        val ui: StateFlow<EditorUiState>

        private val _events = Channel<EditorEvent>(Channel.BUFFERED)
        val events: Flow<EditorEvent> = _events.receiveAsFlow()

        val now: StateFlow<Instant> =
            ticker.ticks().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), Instant.now())

        private class Search {
            val query = MutableStateFlow("")
            val retry = MutableStateFlow(0)
        }

        private val searches: Map<FilterField, Search> = FilterField.entries.associateWith { Search() }

        /** One lookup per field, started when its picker (or the categories chips) is shown. */
        @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
        val options: Map<FilterField, StateFlow<OptionsState>> =
            FilterField.entries.associateWith { field ->
                val search = searches.getValue(field)
                combine(
                    // Clearing is immediate; only non-empty typing waits for the pause.
                    search.query.map { it.trim() }.debounce { if (it.isEmpty()) 0L else TYPE_AHEAD_DEBOUNCE_MS }.distinctUntilChanged(),
                    search.retry,
                ) { text, _ -> text }
                    .flatMapLatest { text ->
                        flow {
                            emit(OptionsState.Loading)
                            emit(
                                when (val result = news.filterOptions(field, text)) {
                                    is Outcome.Success -> OptionsState.Ready(text, result.value)
                                    is Outcome.Failure -> OptionsState.Failed(result.error)
                                },
                            )
                        }
                    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), OptionsState.Loading)
            }

        private data class EstimateKey(
            val filters: SubscriptionFilters,
            val cadence: Cadence?,
            val zone: ZoneId,
        )

        private val estimateRetries = MutableStateFlow(0)

        /** What the draft would have sent. Only its filters, schedule and zone matter, so typing a name asks nothing. */
        @OptIn(ExperimentalCoroutinesApi::class)
        val estimate: StateFlow<EstimateState>

        init {
            val restored = saved(KEY_DRAFT)
            val start = if (id != null) null else prefill?.let { EditorDraft.from(it) } ?: EditorDraft.seed()
            core =
                MutableStateFlow(
                    Core(
                        draft = restored ?: start ?: EditorDraft.seed(),
                        start = start,
                        load = if (id == null) EditorLoad.Ready else EditorLoad.Loading,
                    ),
                )
            ui = core.map(::toUi).stateIn(viewModelScope, SharingStarted.Eagerly, toUi(core.value))
            estimate =
                combine(
                    core.map { c ->
                        if (c.load != EditorLoad.Ready) return@map null
                        val draft = c.draft.toDomain()
                        EstimateKey(draft.filters, draft.toCadence(), draft.timezone)
                    }.distinctUntilChanged(),
                    estimateRetries,
                ) { key, _ -> key }
                    .transformLatest { key ->
                        when {
                            key == null -> emit(EstimateState.Hidden)
                            key.filters.isEmpty -> emit(EstimateState.NoFilter)
                            else -> {
                                emit(EstimateState.Loading)
                                delay(ESTIMATE_DEBOUNCE_MS)
                                emit(estimate(key))
                            }
                        }
                    }.stateIn(viewModelScope, SharingStarted.Eagerly, EstimateState.Hidden)
            if (id != null) loadOriginal(id)
            checkPrefilledMalware()
        }

        private suspend fun estimate(key: EstimateKey): EstimateState {
            val plan = planEstimate(key.cadence, key.zone, clock.instant().truncatedTo(ChronoUnit.SECONDS))
            return when (val result = insights.cardsIn(key.filters, plan.from, plan.to)) {
                is Outcome.Success -> EstimateState.Ready(estimateLine(key.cadence, plan, result.value), key.filters, plan.from, plan.to)
                is Outcome.Failure -> EstimateState.Failed
            }
        }

        fun onRetryEstimate() {
            estimateRetries.update { it + 1 }
        }

        /** A story can name malware the server does not offer as a filter; say so before the save is refused. */
        private fun checkPrefilledMalware() {
            val names = prefill?.toFilters()?.get(FilterField.RansomwareFamilies).orEmpty()
            names.forEach { name ->
                viewModelScope.launch {
                    val result = news.filterOptions(FilterField.RansomwareFamilies, name)
                    if (result is Outcome.Success && result.value.none { it.value == name }) {
                        core.update { it.copy(unlisted = it.unlisted + name) }
                    }
                }
            }
        }

        /** Loads the saved subscription (edit mode); also the retry after a failure. */
        fun loadOriginal() {
            id?.let { loadOriginal(it) }
        }

        private fun loadOriginal(id: String) {
            core.update { it.copy(load = EditorLoad.Loading) }
            viewModelScope.launch {
                when (val result = repository.get(id)) {
                    is Outcome.Success -> {
                        val original = result.value
                        val fresh = EditorDraft.from(original)
                        val opened = saved(KEY_OPENED)
                        val edited = savedState.contains(KEY_DRAFT)
                        core.update { c ->
                            // A draft in the handle wins: the original only seeds a form that has no draft yet. What
                            // that draft left as it was opened follows the newer copy, so it is not sent back.
                            val seed =
                                when {
                                    !edited -> fresh
                                    opened != null -> c.draft.rebasedOnto(opened, fresh)
                                    else -> c.draft
                                }
                            c.copy(original = original, start = fresh, load = EditorLoad.Ready, draft = seed)
                        }
                        savedState[KEY_OPENED] = json.encodeToString(fresh)
                        if (edited) persist()
                    }
                    is Outcome.Failure -> core.update { it.copy(load = EditorLoad.Failed(result.error)) }
                }
            }
        }

        // ---- edits -------------------------------------------------------------------------------------------

        fun onNameChange(name: String) = edit(EditorField.Name) { it.copy(name = name) }

        fun onTimezoneChange(zoneId: String) = edit(EditorField.Timezone) { it.copy(timezone = zoneId) }

        /** Switches kind with [SubscriptionDraft.withKind], then fills only the inputs the new kind needs and lacks. */
        fun onKindChange(kind: CadenceKind) =
            editDomain(EditorField.Cadence) { draft ->
                val switched = draft.withKind(kind)
                switched.copy(
                    minute = switched.minute ?: if (kind == CadenceKind.Hourly) 0 else null,
                    time = switched.time ?: if (kind in TIME_KINDS) LocalTime.of(9, 0) else null,
                    dayOfWeek = switched.dayOfWeek ?: if (kind == CadenceKind.Weekly) DayOfWeek.MONDAY else null,
                    dayOfMonth = switched.dayOfMonth ?: if (kind == CadenceKind.Monthly || kind == CadenceKind.Yearly) 1 else null,
                    month = switched.month ?: if (kind == CadenceKind.Yearly) Month.JANUARY else null,
                )
            }

        fun onMinuteChange(minute: Int) = editDomain(EditorField.Cadence) { it.copy(minute = minute) }

        fun onTimeChange(time: LocalTime) = editDomain(EditorField.Cadence) { it.copy(time = time) }

        fun onDayOfWeekChange(day: DayOfWeek) = editDomain(EditorField.Cadence) { it.copy(dayOfWeek = day) }

        fun onDayOfMonthChange(day: Int) = editDomain(EditorField.Cadence) { it.copy(dayOfMonth = day) }

        fun onMonthChange(month: Month) = editDomain(EditorField.Cadence) { it.copy(month = month) }

        /** Adds [option] to [field], or removes it when already selected. The label is remembered for display. */
        fun onToggleOption(
            field: FilterField,
            option: FilterOption,
        ) {
            val selected = core.value.draft.selected(field)
            if (option.value in selected) onRemoveValue(field, option.value) else setSelected(field, selected + option.value, option)
        }

        fun onRemoveValue(
            field: FilterField,
            value: String,
        ) = setSelected(field, core.value.draft.selected(field) - value, null, removed = value)

        private fun setSelected(
            field: FilterField,
            values: List<String>,
            added: FilterOption?,
            removed: String? = null,
        ) = edit(EditorField.Filters) { d ->
            val labels =
                d.labels.let { l ->
                    when {
                        added != null -> l + (EditorDraft.labelKey(field, added.value) to added.label)
                        removed != null -> l - EditorDraft.labelKey(field, removed)
                        else -> l
                    }
                }
            d.copy(filters = if (values.isEmpty()) d.filters - field.wireName else d.filters + (field.wireName to values), labels = labels)
        }

        private fun editDomain(
            touch: EditorField,
            transform: (SubscriptionDraft) -> SubscriptionDraft,
        ) = edit(touch) { it.withDomain(transform(it.toDomain())) }

        private fun edit(
            touch: EditorField,
            transform: (EditorDraft) -> EditorDraft,
        ) {
            core.update { c ->
                c.copy(draft = transform(c.draft), touched = c.touched + touch, server = c.server - touch)
            }
            persist()
        }

        private fun saved(key: String): EditorDraft? =
            savedState.get<String>(key)?.let { runCatching { json.decodeFromString<EditorDraft>(it) }.getOrNull() }

        private fun persist() {
            savedState[KEY_DRAFT] = json.encodeToString(core.value.draft)
        }

        // ---- type-ahead --------------------------------------------------------------------------------------

        fun query(field: FilterField): StateFlow<String> = searches.getValue(field).query

        fun onQueryChange(
            field: FilterField,
            text: String,
        ) {
            searches.getValue(field).query.value = text
        }

        /** Runs the lookup of [field] again (its own retry; other fields are not touched). */
        fun onRetryOptions(field: FilterField) {
            searches.getValue(field).retry.update { it + 1 }
        }

        // ---- save --------------------------------------------------------------------------------------------

        fun save() {
            val c = core.value
            if (c.saving || c.load != EditorLoad.Ready) return
            core.update { it.copy(submitted = true) }
            val original = c.original
            // The trap: a pause that confirmed after the editor opened (or a restored draft that never knew the
            // flag) must not turn into an is_paused change. The editor never sends it.
            val domain = c.draft.toDomain().let { if (original != null) it.copy(isPaused = original.isPaused) else it }
            if (domain.validate().isNotEmpty()) return
            core.update { it.copy(saving = true, server = emptyMap()) }
            viewModelScope.launch {
                val result: Outcome<EditorEvent> =
                    if (original == null) {
                        when (val created = repository.create(domain)) {
                            is Outcome.Failure -> created
                            is Outcome.Success -> Outcome.Success(EditorEvent.Created(created.value.id))
                        }
                    } else {
                        val patched =
                            when (val patch = diff(original, domain)) {
                                is Outcome.Failure -> patch
                                is Outcome.Success -> if (patch.value.isEmpty) Outcome.Success(Unit) else repository.update(original.id, patch.value)
                            }
                        when (patched) {
                            is Outcome.Failure -> patched
                            is Outcome.Success -> Outcome.Success(EditorEvent.Saved)
                        }
                    }
                core.update { it.copy(saving = false) }
                when (result) {
                    is Outcome.Success -> _events.send(result.value)
                    is Outcome.Failure -> onSaveFailed(result.error)
                }
            }
        }

        private suspend fun onSaveFailed(error: DataError) {
            val field = (error as? DataError.Validation)?.field?.let(::fieldNamed)
            if (error is DataError.Validation && field != null) {
                core.update { it.copy(server = it.server + (field to error.message)) }
            } else {
                _events.send(EditorEvent.Failed(error))
            }
        }

        // ---- derived state -----------------------------------------------------------------------------------

        private fun toUi(c: Core): EditorUiState {
            val domain = c.draft.toDomain()
            val rules = domain.validate()
            val shown = c.touched + if (c.submitted) EditorField.entries else emptyList()
            val errors = LinkedHashMap<EditorField, FieldError>()
            for (rule in rules) {
                val field = fieldOf(rule)
                if (field in shown && field !in errors) errors[field] = FieldError.Rule(rule)
            }
            // A server message is the freshest word on its field, until that field is edited again.
            c.server.forEach { (field, message) -> errors[field] = FieldError.Server(message) }
            val dirty =
                c.original?.let { original ->
                    (diff(original, domain.copy(isPaused = original.isPaused)) as? Outcome.Success)?.value?.isEmpty == false
                } ?: true
            return EditorUiState(
                isEdit = id != null,
                load = c.load,
                draft = c.draft,
                errors = errors,
                saving = c.saving,
                canSave = c.load == EditorLoad.Ready && rules.isEmpty() && !c.saving && dirty,
                isDirty = c.start != null && c.draft.toDomain() != c.start.toDomain(),
                leftOut = leftOut,
                unlistedName = c.draft.selected(FilterField.RansomwareFamilies).any { it in c.unlisted },
                isPaused = c.original?.isPaused == true,
            )
        }

        companion object {
            const val TYPE_AHEAD_DEBOUNCE_MS = 300L
            const val ESTIMATE_DEBOUNCE_MS = 300L
            private const val KEY_DRAFT = "editor_draft"

            /** The server copy the draft is an edit of, as a form. */
            private const val KEY_OPENED = "editor_opened"
            private const val STOP_TIMEOUT_MS = 5_000L
            private val TIME_KINDS = setOf(CadenceKind.Daily, CadenceKind.Weekly, CadenceKind.Monthly, CadenceKind.Yearly)

            internal fun fieldOf(error: DraftError): EditorField =
                when (error) {
                    DraftError.NameBlank -> EditorField.Name
                    DraftError.NoFilter -> EditorField.Filters
                    is DraftError.MissingCadenceField, is DraftError.CadenceFieldOutOfRange -> EditorField.Cadence
                }

            /** The API names the wire field in the 422; an unknown one has no place on this form. */
            internal fun fieldNamed(name: String): EditorField? =
                when {
                    name == "name" -> EditorField.Name
                    name == "filters" || FilterField.fromWireName(name) != null -> EditorField.Filters
                    name == "cadence" || name.startsWith("cadence_") -> EditorField.Cadence
                    name == "timezone" -> EditorField.Timezone
                    else -> null
                }
        }
    }
