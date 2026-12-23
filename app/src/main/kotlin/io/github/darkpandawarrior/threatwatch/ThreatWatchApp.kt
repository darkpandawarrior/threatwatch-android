package io.github.darkpandawarrior.threatwatch

import io.github.darkpandawarrior.threatwatch.assistant.SystemAssistantAccess
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionFlagStore
import io.github.darkpandawarrior.threatwatch.widget.WidgetStories
import io.github.darkpandawarrior.threatwatch.widget.WidgetRefresh
import io.github.darkpandawarrior.threatwatch.widget.followSessionInWidget
import android.app.Application
import androidx.glance.appwidget.updateAll
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import io.github.darkpandawarrior.threatwatch.core.data.device.SessionObserver
import io.github.darkpandawarrior.threatwatch.core.data.push.NotificationChannelManager
import io.github.darkpandawarrior.threatwatch.core.data.push.PushBootstrap
import io.github.darkpandawarrior.threatwatch.core.data.settings.AppSettings
import io.github.darkpandawarrior.threatwatch.core.network.auth.ApplicationScope
import io.github.darkpandawarrior.threatwatch.feature.debug.lab.LabCleanup
import io.github.darkpandawarrior.threatwatch.widget.ThreatsWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * WorkManager is configured here, not by its startup initializer (removed in the manifest), so the
 * `@HiltWorker` classes get their dependencies.
 */
@HiltAndroidApp
class ThreatWatchApp : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var sessionObserver: SessionObserver

    @Inject lateinit var channels: NotificationChannelManager

    @Inject lateinit var pushBootstrap: PushBootstrap

    @Inject lateinit var crashContext: CrashContext

    @Inject lateinit var settings: AppSettings

    @Inject lateinit var sessionFlag: SessionFlagStore

    @Inject lateinit var widgetStories: WidgetStories

    @Inject lateinit var labCleanup: LabCleanup
    @Inject lateinit var assistantAccess: SystemAssistantAccess

    @Inject
    @field:ApplicationScope
    lateinit var appScope: CoroutineScope

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        channels.ensureChannels()
        sessionObserver.start()
        pushBootstrap.start()
        crashContext.start(backend = BuildConfig.FLAVOR)
        // Test alerts of an attack lab run that the last process did not live to take down.
        appScope.launch { labCleanup.run() }
        // The system is told the stored switch again: it forgets on reinstall and may not be ready on first try.
        appScope.launch { assistantAccess.sync() }
        // Turning the app lock on must take the headlines off the home screen now, not at the widget's next refresh.
        appScope.launch {
            settings.prefs.map { it.appLock }.distinctUntilChanged().collect { ThreatsWidget().updateAll(this@ThreatWatchApp) }
        }
        appScope.launch {
            followSessionInWidget(
                sessionFlag.signedOut,
                widgetStories,
                redraw = { ThreatsWidget().updateAll(this@ThreatWatchApp) },
                refresh = { WidgetRefresh.startIfPlaced(this@ThreatWatchApp) },
            )
        }
    }
}
