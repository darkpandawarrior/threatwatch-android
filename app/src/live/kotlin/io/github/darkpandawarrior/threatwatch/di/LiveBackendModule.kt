package io.github.darkpandawarrior.threatwatch.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.darkpandawarrior.threatwatch.BuildConfig
import io.github.darkpandawarrior.threatwatch.core.network.BackendControls
import io.github.darkpandawarrior.threatwatch.core.network.BaseUrlProvider
import io.github.darkpandawarrior.threatwatch.core.network.CertificatePins
import io.github.darkpandawarrior.threatwatch.core.network.LiveBaseUrlProvider
import io.github.darkpandawarrior.threatwatch.core.network.LiveTokenSource
import io.github.darkpandawarrior.threatwatch.core.network.NoOpBackendControls
import io.github.darkpandawarrior.threatwatch.core.network.auth.TokenSource
import okhttp3.HttpUrl.Companion.toHttpUrl
import javax.inject.Singleton

/**
 * The live flavor's backend bindings: the real API URL and a dev token from the build, and fault controls
 * that do nothing. The fake flavor gets the same three bindings from `:core:network-fake` instead, which
 * is the whole "pick a backend by choosing a build variant" seam: no code edit, no runtime switch.
 */
@Module
@InstallIn(SingletonComponent::class)
object LiveBackendModule {
    @Provides
    @Singleton
    fun baseUrlProvider(): BaseUrlProvider = LiveBaseUrlProvider(BuildConfig.API_BASE_URL)

    /** Pins for the host in [BuildConfig.API_BASE_URL]; [CertificatePins.NONE] unless `-Pthreatwatch.livePins` is set. */
    @Provides
    @Singleton
    fun certificatePins(): CertificatePins =
        CertificatePins.parse(BuildConfig.API_BASE_URL.toHttpUrl().host, BuildConfig.LIVE_PINS)

    @Provides
    @Singleton
    fun tokenSource(): TokenSource = LiveTokenSource(BuildConfig.LIVE_TOKEN)

    @Provides
    @Singleton
    fun backendControls(): BackendControls = NoOpBackendControls
}
