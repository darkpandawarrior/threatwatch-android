package io.github.darkpandawarrior.threatwatch.core.networkfake

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.darkpandawarrior.threatwatch.core.network.BackendConfig
import io.github.darkpandawarrior.threatwatch.core.network.BackendControls
import io.github.darkpandawarrior.threatwatch.core.network.BaseUrlProvider
import io.github.darkpandawarrior.threatwatch.core.network.PlantedStory
import io.github.darkpandawarrior.threatwatch.core.network.SeededPush
import io.github.darkpandawarrior.threatwatch.core.network.ServerCounts
import io.github.darkpandawarrior.threatwatch.core.network.auth.AccessToken
import io.github.darkpandawarrior.threatwatch.core.network.auth.TokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl
import java.io.File
import java.net.InetAddress
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The fake flavor's whole backend: an in-process MockWebServer on 127.0.0.1 plus the state behind it.
 *
 * It plays three roles for the app: [BaseUrlProvider] (where the server is), [TokenSource] (token
 * refresh, deliberately slow) and [BackendControls] (what the debug screen drives). The server starts
 * lazily on the first request, on an IO thread, never on main.
 */
@Singleton
class FakeBackend internal constructor(
    clock: Clock,
    private val refreshDelayMs: Long,
    publishedLog: File? = null,
) : BaseUrlProvider, BackendControls, TokenSource {

    @Inject
    constructor(@ApplicationContext context: Context) :
        this(Clock.systemUTC(), refreshDelayMs = 1_000, publishedLog = File(context.filesDir, "fake_published"))

    /** For tests in other modules: nothing is kept after the process. */
    constructor() : this(Clock.systemUTC(), refreshDelayMs = 1_000)

    private val _config = MutableStateFlow(BackendConfig())
    private val auth = FakeAuth(clock)
    private val server = MockWebServer()
    private val startLock = Mutex()
    private var baseUrl: HttpUrl? = null

    internal val store = FakeStore(clock, publishedLog)

    override val isFake: Boolean = true
    override val config: StateFlow<BackendConfig> = _config.asStateFlow()

    override val seededPush: SeededPush =
        SeededPush(
            subscriptionId = FakeSeed.SUBSCRIPTION_ID,
            windowId = FakeSeed.WINDOW_ID,
            // As the API documents it: the subscription name, then the first headline and how many more.
            title = "Incident alert",
            body = "Ransomware group claims breach of regional hospital network and 2 more",
            matchedCount = 3,
        )

    override fun update(transform: (BackendConfig) -> BackendConfig) {
        _config.update(transform)
        store.resize(_config.value.storyCount, _config.value.subscriptionCount)
    }

    override fun expireTokenNow() = auth.revokeAll()

    override fun publishNow() = store.publishNow()

    override fun plant(stories: List<PlantedStory>) = store.plant(stories)

    override fun unplant() = store.plant(emptyList())

    override fun serverCounts(): ServerCounts = ServerCounts(unauthorized = auth.refusals, tokensIssued = auth.issued, repliesLost = store.repliesLost.get())

    override suspend fun baseUrl(): HttpUrl =
        baseUrl ?: startLock.withLock {
            baseUrl ?: withContext(Dispatchers.IO) {
                server.dispatcher = FakeDispatcher(store, auth, _config)
                server.start(InetAddress.getByName("127.0.0.1"), 0)
                server.url("/api/v1/").also { baseUrl = it }
            }
        }

    /** Takes [refreshDelayMs] (default one second) so the app's refresh path is visibly exercised. */
    override suspend fun refresh(): AccessToken {
        delay(refreshDelayMs)
        return auth.issue(_config.value.tokenTtlSeconds)
    }

    /** For tests: stop the server. The app never calls this; the process owns the server. */
    fun shutdown() = server.close()
}
