package io.github.darkpandawarrior.threatwatch.core.network.di

import android.content.Context
import android.content.pm.ApplicationInfo
import android.security.NetworkSecurityPolicy
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.darkpandawarrior.threatwatch.core.network.BaseUrlInterceptor
import io.github.darkpandawarrior.threatwatch.core.network.CertificatePins
import io.github.darkpandawarrior.threatwatch.core.network.NetworkFactory
import io.github.darkpandawarrior.threatwatch.core.network.RequestLog
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchJson
import io.github.darkpandawarrior.threatwatch.core.network.auth.ApplicationScope
import io.github.darkpandawarrior.threatwatch.core.network.auth.AuthInterceptor
import io.github.darkpandawarrior.threatwatch.core.network.auth.DataStoreSessionFlagStore
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionFlagStore
import io.github.darkpandawarrior.threatwatch.core.network.auth.TokenAuthenticator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.Optional
import javax.inject.Singleton

/** Creates `session.preferences_pb` in the app's files dir. */
private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "session",
    corruptionHandler = DataStoreSessionFlagStore.whenDamaged,
)

/**
 * Wires the HTTP stack. It does NOT bind `BaseUrlProvider`, `TokenSource` or `BackendControls`: the
 * backend flavor does (the fake module in `fake`, the live bindings in `live`), which is exactly the
 * "switch backend by build variant, not by editing code" seam.
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    fun json(): Json = ThreatWatchJson

    @Provides
    @Singleton
    @ApplicationScope
    fun applicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @Singleton
    fun sessionFlagStore(@ApplicationContext context: Context): SessionFlagStore =
        DataStoreSessionFlagStore(context.sessionDataStore)

    /** Headers and bodies are kept only when the app is debuggable; the log is in memory and never persisted. */
    @Provides
    @Singleton
    fun requestLog(@ApplicationContext context: Context): RequestLog =
        RequestLog(keepDetail = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0)

    @Provides
    @Singleton
    fun okHttpClient(
        @ApplicationContext context: Context,
        baseUrlInterceptor: BaseUrlInterceptor,
        authInterceptor: AuthInterceptor,
        authenticator: TokenAuthenticator,
        pins: Optional<CertificatePins>,
        requestLog: RequestLog,
    ): OkHttpClient {
        val debuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        // The network security config is the single source of truth for cleartext: ask it, rather than
        // keeping a second flag. Strict (live) config -> false; fake flavor allows loopback only.
        val cleartext = NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted("127.0.0.1")
        return NetworkFactory.okHttpClient(
            baseUrlInterceptor,
            authInterceptor,
            authenticator,
            logToConsole = debuggable,
            pins = pins.orElse(CertificatePins.NONE),
            allowCleartext = cleartext,
            requestLog = requestLog,
        )
    }

    @Provides
    @Singleton
    fun threatWatchApi(client: OkHttpClient, json: Json): ThreatWatchApi = NetworkFactory.api(client, json)
}
