package io.github.darkpandawarrior.threatwatch.core.network

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [Offline] makes the fake server hang up without answering, so the client sees a dropped connection
 * (`IOException` -> `NetworkError.NoConnection`). The server is in-process on localhost, so airplane mode
 * cannot do this; this is how the offline UI is exercised on the fake flavor.
 */
enum class FailureMode { None, Unauthorized, ServerError, Timeout, Offline }

/** [Once] fires on the next request that reaches the handler stage, then resets to [FailureMode.None]. */
enum class FailureScope { Once, Always }

data class BackendConfig(
    val latencyMs: Long = 300,
    val failureMode: FailureMode = FailureMode.None,
    val failureScope: FailureScope = FailureScope.Once,
    val tokenTtlSeconds: Int = 120,
)

/**
 * What the debug screen can do to the backend. It lives here, not in the fake module, so the debug
 * feature depends on an interface the live flavor also satisfies ([NoOpBackendControls]).
 */
interface BackendControls {
    /** False for the live backend: the debug screen hides the fault controls. */
    val isFake: Boolean
    val config: StateFlow<BackendConfig>

    fun update(transform: (BackendConfig) -> BackendConfig)

    /** Revoke the access token the server currently accepts, so the next request gets a real 401. */
    fun expireTokenNow()
}

object NoOpBackendControls : BackendControls {
    override val isFake: Boolean = false
    override val config: StateFlow<BackendConfig> = MutableStateFlow(BackendConfig()).asStateFlow()

    override fun update(transform: (BackendConfig) -> BackendConfig) = Unit

    override fun expireTokenNow() = Unit
}
