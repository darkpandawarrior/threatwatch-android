package io.github.darkpandawarrior.threatwatch.core.data.push

import android.content.Context
import android.os.Build
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import io.github.darkpandawarrior.threatwatch.core.domain.AlertTarget

/**
 * Adds the story titles to an alert the push service has already posted. WorkManager keeps the process alive for
 * it after the service has returned. One try: an alert without titles is still complete. Only the alert's link is
 * stored with the work, never the text of the push.
 */
@HiltWorker
class AlertTitlesWorker
    @AssistedInject
    constructor(
        @Assisted appContext: Context,
        @Assisted params: WorkerParameters,
        private val notifier: AlertNotifier,
    ) : CoroutineWorker(appContext, params) {
        override suspend fun doWork(): Result {
            AlertLinks.fromUri(inputData.getString(KEY_LINK))?.let { notifier.addTitles(it) }
            return Result.success()
        }

        internal companion object {
            private const val KEY_LINK = "link"

            fun enqueue(
                context: Context,
                target: AlertTarget,
            ) {
                val request =
                    OneTimeWorkRequestBuilder<AlertTitlesWorker>()
                        .setInputData(workDataOf(KEY_LINK to AlertLinks.uri(target).toString()))
                        .apply {
                            // Before Android 12 expedited work runs as a foreground service, which this app does not use.
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                            }
                        }.build()
                WorkManager.getInstance(context)
                    .enqueueUniqueWork("alert-titles-${target.windowId}", ExistingWorkPolicy.REPLACE, request)
            }
        }
    }
