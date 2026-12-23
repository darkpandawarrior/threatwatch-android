package io.github.darkpandawarrior.threatwatch.widget

import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionFlagStore
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import io.github.darkpandawarrior.threatwatch.core.domain.NewsRepository
import kotlinx.coroutines.flow.Flow
import java.util.concurrent.TimeUnit

/**
 * Fetches what the widget may show and redraws it, bringing the saved feed up to date on the way. A refresh that cannot
 * reach the server redraws what was last fetched, so the ages stay right; it retries a few times with WorkManager's
 * backoff and then waits for the next hour.
 */
@HiltWorker
class WidgetRefreshWorker
    @AssistedInject
    constructor(
        @Assisted appContext: Context,
        @Assisted params: WorkerParameters,
        private val news: NewsRepository,
        private val stories: WidgetStories,
        private val session: SessionFlagStore,
    ) : CoroutineWorker(appContext, params) {
        override suspend fun doWork(): Result {
            val reached = fetchWidgetStories(news, stories, session.signedOut)
            ThreatsWidget().updateAll(applicationContext)
            return if (reached || runAttemptCount >= MAX_ATTEMPTS) Result.success() else Result.retry()
        }

        private companion object {
            const val MAX_ATTEMPTS = 3
        }
    }

/**
 * Fetches what the widget may show and keeps it, for a signed-in reader only: the widget is read without opening the
 * app. False when the server could not be reached.
 */
internal suspend fun fetchWidgetStories(
    news: NewsRepository,
    stories: WidgetStories,
    signedOut: Flow<Boolean>,
): Boolean {
    if (signedOut.first()) {
        stories.clear()
        return true
    }
    val fetched = news.widgetHead(WIDGET_ROWS) ?: return false
    // The session may have ended while the server was answering.
    if (!signedOut.first()) stories.save(fetched)
    // Read again after the save: a sign-out that cleared between the read and the save would be written over.
    if (signedOut.first()) stories.clear()
    return true
}

/**
 * Keeps the widget in step with the session: its copy is emptied each time the session ends, and when a process starts
 * signed out; signing in again redraws it and asks for headlines, which would otherwise wait for the hourly refresh.
 * Never returns.
 */
internal suspend fun followSessionInWidget(
    signedOut: Flow<Boolean>,
    stories: WidgetStories,
    redraw: suspend () -> Unit,
    refresh: suspend () -> Unit,
) {
    var wasSignedOut = false
    signedOut.distinctUntilChanged().collect { out ->
        if (out) stories.clear()
        if (out || wasSignedOut) redraw()
        if (!out && wasSignedOut) refresh()
        wasSignedOut = out
    }
}

internal object WidgetRefresh {
    private const val PERIODIC = "widget-refresh"
    private const val NOW = "widget-refresh-now"
    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** An hourly refresh, plus one right now so a freshly added widget is not empty. */
    fun start(context: Context) {
        val work = WorkManager.getInstance(context)
        work.enqueueUniquePeriodicWork(
            PERIODIC,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<WidgetRefreshWorker>(1, TimeUnit.HOURS).setConstraints(online).build(),
        )
        work.enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<WidgetRefreshWorker>().setConstraints(online).build())
    }

    /** [start] again when a widget is on a home screen; without one there is nothing to fetch for. */
    suspend fun startIfPlaced(context: Context) {
        if (GlanceAppWidgetManager(context).getGlanceIds(ThreatsWidget::class.java).isNotEmpty()) start(context)
    }

    fun stop(context: Context) {
        val work = WorkManager.getInstance(context)
        work.cancelUniqueWork(PERIODIC)
        work.cancelUniqueWork(NOW)
    }
}
