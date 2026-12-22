package io.github.darkpandawarrior.threatwatch.widget

import android.content.Context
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
import java.util.concurrent.TimeUnit

/**
 * Brings the saved feed up to date and redraws the widget. A refresh that cannot reach the server still redraws, so the
 * widget never shows less than the app would; it retries a few times with WorkManager's backoff and then waits for the
 * next hour.
 */
@HiltWorker
class WidgetRefreshWorker
    @AssistedInject
    constructor(
        @Assisted appContext: Context,
        @Assisted params: WorkerParameters,
        private val news: NewsRepository,
    ) : CoroutineWorker(appContext, params) {
        override suspend fun doWork(): Result {
            val fresh = news.refreshHead()
            ThreatsWidget().updateAll(applicationContext)
            return if (fresh || runAttemptCount >= MAX_ATTEMPTS) Result.success() else Result.retry()
        }

        private companion object {
            const val MAX_ATTEMPTS = 3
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

    fun stop(context: Context) {
        val work = WorkManager.getInstance(context)
        work.cancelUniqueWork(PERIODIC)
        work.cancelUniqueWork(NOW)
    }
}
