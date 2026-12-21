package io.github.darkpandawarrior.threatwatch.core.data.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.darkpandawarrior.threatwatch.core.data.ErrorReporter
import io.github.darkpandawarrior.threatwatch.core.data.NewsRepositoryImpl
import io.github.darkpandawarrior.threatwatch.core.data.NoOpErrorReporter
import io.github.darkpandawarrior.threatwatch.core.domain.FeedCacheStatus
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds
    abstract fun newsRepository(impl: NewsRepositoryImpl): NewsRepository

    @Binds
    abstract fun feedCacheStatus(impl: NewsRepositoryImpl): FeedCacheStatus

    companion object {
        /** Replaced by the Crashlytics reporter when the push lane lands; until then non-fatals go nowhere. */
        @Provides
        @Singleton
        fun errorReporter(): ErrorReporter = NoOpErrorReporter
    }
}
