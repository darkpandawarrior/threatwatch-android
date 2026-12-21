package io.github.darkpandawarrior.threatwatch

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import io.github.darkpandawarrior.threatwatch.core.data.device.SessionObserver
import io.github.darkpandawarrior.threatwatch.core.data.push.NotificationChannelManager
import io.github.darkpandawarrior.threatwatch.core.data.push.PushBootstrap
import javax.inject.Inject

/**
 * WorkManager is configured here, not by its startup initializer (removed in the manifest), so the
 * `@HiltWorker` registration and revoke workers get their dependencies.
 */
@HiltAndroidApp
class ThreatWatchApp : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var sessionObserver: SessionObserver

    @Inject lateinit var channels: NotificationChannelManager

    @Inject lateinit var pushBootstrap: PushBootstrap

    @Inject lateinit var crashContext: CrashContext

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        channels.ensureChannels()
        sessionObserver.start()
        pushBootstrap.start()
        crashContext.start(backend = BuildConfig.FLAVOR)
    }
}
