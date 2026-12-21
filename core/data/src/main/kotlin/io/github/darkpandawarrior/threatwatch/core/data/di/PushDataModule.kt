package io.github.darkpandawarrior.threatwatch.core.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.darkpandawarrior.threatwatch.core.data.install.InstallId
import io.github.darkpandawarrior.threatwatch.core.data.install.InstallIdSource
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertNotifier
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertPoster

@Module
@InstallIn(SingletonComponent::class)
abstract class PushDataModule {
    @Binds abstract fun alertPoster(impl: AlertNotifier): AlertPoster

    @Binds abstract fun installIdSource(impl: InstallId): InstallIdSource
}
