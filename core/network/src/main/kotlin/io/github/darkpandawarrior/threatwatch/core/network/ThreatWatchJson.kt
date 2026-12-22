package io.github.darkpandawarrior.threatwatch.core.network

import kotlinx.serialization.json.Json

/**
 * The lenient JSON configuration for API traffic and the cached story body.
 *  - ignoreUnknownKeys: the backend may add fields without breaking old installs.
 *  - explicitNulls = false: a null property is omitted on encode, and a missing one decodes to null.
 *  - coerceInputValues: an unexpected null for a non-null field with a default falls back to the default.
 */
val ThreatWatchJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
}
