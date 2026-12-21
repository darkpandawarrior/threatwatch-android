package io.github.darkpandawarrior.threatwatch.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.darkpandawarrior.threatwatch.core.data.AllowListedErrorReporter
import io.github.darkpandawarrior.threatwatch.core.data.ErrorReporter
import io.github.darkpandawarrior.threatwatch.push.FirebaseCrashSink
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ReportingModule {
    /** Crashlytics behind the crash-key allow list; features and repositories only ever see [ErrorReporter]. */
    @Provides
    @Singleton
    fun errorReporter(sink: FirebaseCrashSink): ErrorReporter = AllowListedErrorReporter(sink)
}
