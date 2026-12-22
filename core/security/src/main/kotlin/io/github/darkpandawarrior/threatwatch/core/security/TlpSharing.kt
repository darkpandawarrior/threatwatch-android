package io.github.darkpandawarrior.threatwatch.core.security

import io.github.darkpandawarrior.threatwatch.core.model.Tlp

/** Who a report may be passed on to, following TLP 2.0 (https://www.first.org/tlp/). */
enum class TlpSharing {
    /** CLEAR and GREEN: share, and read aloud. */
    Open,

    /** AMBER: the reader's organisation and its clients, on a need to know basis. */
    OrganisationAndClients,

    /** AMBER+STRICT: the reader's organisation only. */
    OrganisationOnly,

    /** RED, and any marking that is unreadable or not known yet: not from this app. */
    Blocked,
}

/** `null` means the story is still loading. It fails closed, like [Tlp.Unknown]. */
fun tlpSharing(tlp: Tlp?): TlpSharing =
    when (tlp) {
        Tlp.Clear, Tlp.Green -> TlpSharing.Open
        Tlp.Amber -> TlpSharing.OrganisationAndClients
        Tlp.AmberStrict -> TlpSharing.OrganisationOnly
        Tlp.Red, Tlp.Unknown, null -> TlpSharing.Blocked
    }
