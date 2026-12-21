package io.github.darkpandawarrior.threatwatch.core.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.darkpandawarrior.threatwatch.core.data.NewsRepositoryImpl
import io.github.darkpandawarrior.threatwatch.core.domain.FeedCacheStatus
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository

/** The `ErrorReporter` is bound by `:app` (Crashlytics lives there); tests use `NoOpErrorReporter`. */
@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds
    abstract fun newsRepository(impl: NewsRepositoryImpl): NewsRepository

    @Binds
    abstract fun feedCacheStatus(impl: NewsRepositoryImpl): FeedCacheStatus
}
