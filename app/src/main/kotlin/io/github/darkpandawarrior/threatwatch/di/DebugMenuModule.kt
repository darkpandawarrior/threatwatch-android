package io.github.darkpandawarrior.threatwatch.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.darkpandawarrior.threatwatch.BuildConfig
import io.github.darkpandawarrior.threatwatch.core.network.RequestLog
import javax.inject.Singleton

/** What the debug menu needs from the build. */
@Module
@InstallIn(SingletonComponent::class)
object DebugMenuModule {
    /** Headers and bodies are kept only where there is a menu to read them. The log is in memory and never persisted. */
    @Provides
    @Singleton
    fun requestLog(): RequestLog = RequestLog(keepDetail = BuildConfig.DEBUG_MENU)
}
