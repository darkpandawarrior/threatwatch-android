package io.github.darkpandawarrior.threatwatch.feature.debug

import io.github.darkpandawarrior.threatwatch.core.network.BackendConfig
import io.github.darkpandawarrior.threatwatch.core.network.FailureMode
import io.github.darkpandawarrior.threatwatch.core.network.FailureScope

private const val SLOW_MS = 3_000L

/** One chip, several controls. [ExpiredToken] also revokes the token, which no setting can hold. */
enum class ScenarioPreset {
    Normal,
    Offline,
    Slow,
    ServerErrors,
    ExpiredToken,
    ;

    /** The backend as this preset leaves it. Latency, mode and scope are all set, so no earlier choice lingers. */
    fun applyTo(config: BackendConfig): BackendConfig {
        // How much data there is belongs to no scenario, so it stays.
        val normal =
            BackendConfig(
                tokenTtlSeconds = config.tokenTtlSeconds,
                storyCount = config.storyCount,
                subscriptionCount = config.subscriptionCount,
            )
        return when (this) {
            Normal, ExpiredToken -> normal
            Offline -> normal.copy(failureMode = FailureMode.Offline, failureScope = FailureScope.Always)
            Slow -> normal.copy(latencyMs = SLOW_MS)
            ServerErrors -> normal.copy(failureMode = FailureMode.ServerError, failureScope = FailureScope.Always)
        }
    }

    /** Whether the chip should look selected: an expired token is an event, not a setting. */
    fun isActive(config: BackendConfig): Boolean = this != ExpiredToken && applyTo(config) == config
}
