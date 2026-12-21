package io.github.darkpandawarrior.threatwatch.core.networkfake.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.darkpandawarrior.threatwatch.core.network.BackendControls
import io.github.darkpandawarrior.threatwatch.core.network.BaseUrlProvider
import io.github.darkpandawarrior.threatwatch.core.network.auth.TokenSource
import io.github.darkpandawarrior.threatwatch.core.networkfake.FakeBackend

/** Present only in the fake flavor (this module is linked through `fakeImplementation`). */
@Module
@InstallIn(SingletonComponent::class)
abstract class FakeBackendModule {
    @Binds abstract fun baseUrlProvider(impl: FakeBackend): BaseUrlProvider

    @Binds abstract fun backendControls(impl: FakeBackend): BackendControls

    @Binds abstract fun tokenSource(impl: FakeBackend): TokenSource
}
