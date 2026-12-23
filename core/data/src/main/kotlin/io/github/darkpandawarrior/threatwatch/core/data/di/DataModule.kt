package io.github.darkpandawarrior.threatwatch.core.data.di

import io.github.darkpandawarrior.threatwatch.core.data.settings.AppSettings
import io.github.darkpandawarrior.threatwatch.core.domain.ask.VisitLog
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.darkpandawarrior.threatwatch.core.data.InsightRepositoryImpl
import io.github.darkpandawarrior.threatwatch.core.data.NewsRepositoryImpl
import io.github.darkpandawarrior.threatwatch.core.data.SavedFeedStatus
import io.github.darkpandawarrior.threatwatch.core.data.live.LiveFeedCheck
import io.github.darkpandawarrior.threatwatch.core.data.live.appOnScreen
import io.github.darkpandawarrior.threatwatch.core.data.live.online
import io.github.darkpandawarrior.threatwatch.core.domain.DefaultDispatcher
import io.github.darkpandawarrior.threatwatch.core.domain.FeedCacheStatus
import io.github.darkpandawarrior.threatwatch.core.domain.InsightRepository
import io.github.darkpandawarrior.threatwatch.core.domain.LiveCheck
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import io.github.darkpandawarrior.threatwatch.core.network.auth.ApplicationScope
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionManager
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionState
import java.time.Clock
import javax.inject.Singleton
import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** The `ErrorReporter` is bound by `:app` (Crashlytics lives there); tests use `NoOpErrorReporter`. */
@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds
    abstract fun newsRepository(impl: NewsRepositoryImpl): NewsRepository

    @Binds
    abstract fun visitLog(impl: AppSettings): VisitLog

    @Binds
    abstract fun insightRepository(impl: InsightRepositoryImpl): InsightRepository

    companion object {
        /** What "the last 24 hours" is counted back from. */
        @Provides
        fun clock(): Clock = Clock.systemUTC()

        @Provides
        @DefaultDispatcher
        fun defaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

        @Provides
        @Singleton
        internal fun feedCacheStatus(
            repository: NewsRepositoryImpl,
            @ApplicationScope scope: CoroutineScope,
            @ApplicationContext context: Context,
        ): FeedCacheStatus = SavedFeedStatus(repository.freshness, repository.savedAt, context.online(), scope)

        /** Checks while the app is on screen, online and signed in. Signed out, every request would only be refused. */
        @Provides
        @Singleton
        internal fun liveCheck(
            head: NewsRepositoryImpl,
            clock: Clock,
            session: SessionManager,
            @ApplicationScope scope: CoroutineScope,
            @ApplicationContext context: Context,
        ): LiveCheck =
            LiveFeedCheck(
                head,
                clock,
                scope,
                combine(appOnScreen(), context.online(), session.state) { onScreen, online, signed ->
                    onScreen && online && signed is SessionState.SignedIn
                },
                session.state.map { it is SessionState.SignedOut },
            )
    }
}
