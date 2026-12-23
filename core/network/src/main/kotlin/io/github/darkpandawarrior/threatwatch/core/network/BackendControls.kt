package io.github.darkpandawarrior.threatwatch.core.network

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [Offline] makes the fake server hang up mid-response, so the client sees a dropped connection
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
    /** How many seeded stories and subscriptions the fake server holds: the "Data size" control. */
    val storyCount: Int = SEEDED_STORIES,
    val subscriptionCount: Int = SEEDED_SUBSCRIPTIONS,
    /** The server does what is asked and hangs up instead of answering, as when a connection dies on the way back. */
    val loseReplies: Boolean = false,
) {
    companion object {
        const val SEEDED_STORIES = 80
        const val SEEDED_SUBSCRIPTIONS = 3
        val STORY_COUNTS = listOf(SEEDED_STORIES, 1_000, 10_000)
        val SUBSCRIPTION_COUNTS = listOf(SEEDED_SUBSCRIPTIONS, 50, 500)
    }
}

/**
 * The push the fake server "would have sent" for its seeded subscription and window, so the debug screen can
 * post the same notification a real FCM data message would, with ids that open real (fake) data.
 */
data class SeededPush(
    val subscriptionId: String,
    val windowId: String,
    val title: String,
    val body: String,
    val matchedCount: Int,
)

/** What the server inside the app has counted since the process started, for the attack lab. */
data class ServerCounts(
    /** Requests answered 401. */
    val unauthorized: Int = 0,
    /** Access tokens handed out, so one for every refresh. */
    val tokensIssued: Int = 0,
    /** Requests that were handled and whose answer was then thrown away. */
    val repliesLost: Int = 0,
)

/**
 * A story the attack lab has the server hand out by its [key]. It is in no list, so no screen comes across it, unless
 * [inWindows] puts it at the head of every alert window while it is planted.
 */
data class PlantedStory(
    val key: String,
    val title: String,
    val sourceUrl: String,
    val actor: String? = null,
    val summary: String? = null,
    val inWindows: Boolean = false,
)

/**
 * What the debug screen can do to the backend. It lives here, not in the fake module, so the debug
 * feature depends on an interface the live flavor also satisfies ([NoOpBackendControls]).
 */
interface BackendControls {
    /** False for the live backend: the debug screen hides the fault controls. */
    val isFake: Boolean
    val config: StateFlow<BackendConfig>

    /** Null for the live backend (there is no seeded window there); the debug button is disabled then. */
    val seededPush: SeededPush?

    fun update(transform: (BackendConfig) -> BackendConfig)

    /** Revoke the access token the server currently accepts, so the next request gets a real 401. */
    fun expireTokenNow()

    /** Makes the fake server publish its next story now, without waiting for its own timer. */
    fun publishNow()

    /** All zero for the live backend, which is not ours to count on. */
    fun serverCounts(): ServerCounts = ServerCounts()

    /** Serves [stories] by key until [unplant]. Nothing on the live backend. */
    fun plant(stories: List<PlantedStory>) = Unit

    fun unplant() = Unit
}

object NoOpBackendControls : BackendControls {
    override val isFake: Boolean = false
    override val config: StateFlow<BackendConfig> = MutableStateFlow(BackendConfig()).asStateFlow()
    override val seededPush: SeededPush? = null

    override fun update(transform: (BackendConfig) -> BackendConfig) = Unit

    override fun expireTokenNow() = Unit

    override fun publishNow() = Unit
}
