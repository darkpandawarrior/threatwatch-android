package io.github.darkpandawarrior.threatwatch.core.data.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.darkpandawarrior.threatwatch.core.data.ask.MlKitPhoneModel
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.domain.ask.AskEngine
import io.github.darkpandawarrior.threatwatch.core.domain.ask.AskMemory
import io.github.darkpandawarrior.threatwatch.core.domain.ask.AskStories
import io.github.darkpandawarrior.threatwatch.core.domain.ask.OnDeviceAsk
import io.github.darkpandawarrior.threatwatch.core.domain.ask.PhoneModel
import java.time.Clock
import java.time.ZoneId
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AskModule {
    @Binds
    abstract fun phoneModel(impl: MlKitPhoneModel): PhoneModel

    @Binds
    abstract fun askEngine(impl: OnDeviceAsk): AskEngine

    @Binds
    abstract fun askMemory(impl: OnDeviceAsk): AskMemory

    companion object {
        @Provides
        @Singleton
        fun onDeviceAsk(
            phone: PhoneModel,
            news: NewsRepository,
            clock: Clock,
        ): OnDeviceAsk = OnDeviceAsk(phone, AskStories(news), clock) { ZoneId.systemDefault() }
    }
}
