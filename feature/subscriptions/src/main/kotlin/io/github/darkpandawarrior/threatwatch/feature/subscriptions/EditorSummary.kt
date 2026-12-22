package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import io.github.darkpandawarrior.threatwatch.core.domain.CadenceFormatter
import io.github.darkpandawarrior.threatwatch.core.domain.DraftError
import io.github.darkpandawarrior.threatwatch.core.domain.NextFirePreview
import io.github.darkpandawarrior.threatwatch.core.domain.RelativeTime
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionDraft
import io.github.darkpandawarrior.threatwatch.core.model.Cadence
import java.time.Instant

/** The editor's live "this is what you are setting up" card. */
sealed interface EditorSummary {
    /** [cadence] is the sentence ("Weekly, Mondays 09:00, Asia/Kolkata"); [next] the estimated countdown. */
    data class Ready(
        val cadence: String,
        val next: String,
    ) : EditorSummary

    /** Realtime: no time to name and no zone that would change it. */
    data object AsPublished : EditorSummary

    /** The cadence cannot be built yet; say what is missing instead of showing a wrong sentence. */
    data class Incomplete(val missing: List<DraftError>) : EditorSummary
}

/** Pure, so the card's rules are tested without Compose. The next fire is a client ESTIMATE; the server decides. */
fun editorSummary(
    draft: SubscriptionDraft,
    now: Instant,
): EditorSummary {
    val cadence = draft.toCadence() ?: return EditorSummary.Incomplete(draft.validate().filter { it !is DraftError.NameBlank && it !is DraftError.NoFilter })
    if (cadence == Cadence.Realtime) return EditorSummary.AsPublished
    val zone = draft.timezone
    return EditorSummary.Ready(
        cadence = CadenceFormatter.summary(cadence, zone),
        next = RelativeTime.untilFire(now, NextFirePreview.next(cadence, zone, now), isPaused = false),
    )
}
