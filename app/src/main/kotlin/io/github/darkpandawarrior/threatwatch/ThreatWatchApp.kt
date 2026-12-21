package io.github.darkpandawarrior.threatwatch

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import io.github.darkpandawarrior.threatwatch.core.data.device.SessionObserver
import javax.inject.Inject

/**
 * WorkManager is configured here, not by its startup initializer (removed in the manifest), so the
 * `@HiltWorker` registration and revoke workers get their dependencies.
 */
@HiltAndroidApp
class ThreatWatchApp : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var sessionObserver: SessionObserver

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        sessionObserver.start()
    }
}
