package io.github.darkpandawarrior.threatwatch.core.domain

import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.FilterField
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Subscription
import java.time.ZoneId

/**
 * Only what changed, mirroring the PATCH semantics: an omitted field is left alone, an empty filter
 * list clears that field, and [cadence] always carries the whole cadence group.
 */
data class SubscriptionPatch(
    val name: String? = null,
    val filters: Map<FilterField, List<String>> = emptyMap(),
    val cadence: Cadence? = null,
    val timezone: ZoneId? = null,
    val isPaused: Boolean? = null,
) {
    val isEmpty: Boolean
        get() = name == null && filters.isEmpty() && cadence == null && timezone == null && isPaused == null
}

/**
 * The patch that turns [original] into [draft]. Failure when the draft is not valid, which covers
 * the server rules "at least one filter must remain" and "send cadence with all of its fields".
 * Filter lists are compared as sets, since the values inside one filter are OR-ed.
 */
fun diff(
    original: Subscription,
    draft: SubscriptionDraft,
): Outcome<SubscriptionPatch> {
    draft.validate().firstOrNull()?.let { return Outcome.Failure(it.toValidation()) }
    val cadence = checkNotNull(draft.toCadence()) { "a valid draft always has a cadence" }

    val changedFilters =
        FilterField.entries
            .filter { draft.filters[it].toSet() != original.filters[it].toSet() }
            .associateWith { draft.filters[it] }

    return Outcome.Success(
        SubscriptionPatch(
            name = draft.name.takeIf { it != original.name },
            filters = changedFilters,
            cadence = cadence.takeIf { it != original.cadence },
            timezone = draft.timezone.takeIf { it != original.timezone },
            isPaused = draft.isPaused.takeIf { it != original.isPaused },
        ),
    )
}

/** The field-level error the editor and the repository both show for an invalid draft. */
fun DraftError.toValidation(): DataError.Validation =
    when (this) {
        DraftError.NameBlank -> DataError.Validation("name", "Name must not be blank")
        DraftError.NoFilter -> DataError.Validation("filters", "At least one filter must remain")
        is DraftError.MissingCadenceField ->
            DataError.Validation("cadence", "Missing cadence field: ${field.name}")
        is DraftError.CadenceFieldOutOfRange ->
            DataError.Validation("cadence", "Cadence field out of range: ${field.name}")
    }
