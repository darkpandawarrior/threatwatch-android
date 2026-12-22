package io.github.darkpandawarrior.threatwatch.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.darkpandawarrior.threatwatch.BuildConfig
import io.github.darkpandawarrior.threatwatch.core.database.BackendId

/** The build knows which backend it talks to; the modules that keep things on the phone are told here. */
@Module
@InstallIn(SingletonComponent::class)
object BackendIdModule {
    @Provides
    fun backendId(): BackendId = BackendId(BuildConfig.API_BASE_URL)
}
