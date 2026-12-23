package io.github.darkpandawarrior.threatwatch.core.data.push

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import io.github.darkpandawarrior.threatwatch.core.data.subscription.PauseSender
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionFlagStore
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * "Remind me in 1 hour": posts the alert again. The work is in WorkManager's database, so it outlives the process,
 * and unlike [AlertTitlesWorker] it has to keep the push's title and body, because nothing else still has them
 * once the alert is down. Sign-out deletes it.
 *
 * It asks the server first and stays quiet unless the answer is that the subscription is still active. No answer
 * is tried again a few times and then given up. [AlertPoster.deliver] then refuses after sign-out or with
 * notifications off, and asks for the titles as it did the first time.
 */
@HiltWorker
class AlertReminderWorker
    @AssistedInject
    constructor(
        @Assisted appContext: Context,
        @Assisted params: WorkerParameters,
        private val subscriptions: PauseSender,
        private val session: SessionFlagStore,
        private val notifier: AlertNotifier,
    ) : CoroutineWorker(appContext, params) {
        override suspend fun doWork(): Result {
            val target = AlertLinks.fromUri(inputData.getString(KEY_LINK)) ?: return Result.success()
            if (session.signedOut.first()) return Result.success()
            return when (val now = subscriptions.read(target.subscriptionId)) {
                is Outcome.Success -> {
                    if (!now.value.isPaused) {
                        notifier.deliver(
                            PushContent(
                                target = target,
                                title = inputData.getString(KEY_TITLE),
                                body = inputData.getString(KEY_BODY),
                                matchedCount = inputData.getInt(KEY_COUNT, 0),
                            ),
                        )
                    }
                    Result.success()
                }
                is Outcome.Failure -> if (mayPass(now.error) && runAttemptCount < MAX_TRIES - 1) Result.retry() else Result.success()
            }
        }

        private fun mayPass(error: DataError) = error is DataError.Network && error != DataError.Network.Unauthorized

        internal companion object {
            const val TAG = "alert-reminder"
            const val DELAY_HOURS = 1L
            const val MAX_TRIES = 5

            private const val KEY_LINK = "link"
            private const val KEY_TITLE = "title"
            private const val KEY_BODY = "body"
            private const val KEY_COUNT = "count"

            fun nameFor(windowId: String) = "$TAG-$windowId"

            fun inputFor(content: PushContent) =
                workDataOf(
                    KEY_LINK to AlertLinks.uri(content.target).toString(),
                    KEY_TITLE to content.title,
                    KEY_BODY to content.body,
                    KEY_COUNT to content.matchedCount,
                )

            /** Blocks for the database write, so the caller can rely on the reminder once this returns. */
            fun enqueue(
                context: Context,
                content: PushContent,
            ) {
                val request =
                    OneTimeWorkRequestBuilder<AlertReminderWorker>()
                        .setInitialDelay(DELAY_HOURS, TimeUnit.HOURS)
                        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                        .setInputData(inputFor(content))
                        .addTag(TAG)
                        .build()
                WorkManager.getInstance(context)
                    .enqueueUniqueWork(nameFor(content.target.windowId), ExistingWorkPolicy.REPLACE, request)
                    .result
                    .get()
            }

            /** Pruning removes the cancelled rows, and with them the text they hold. */
            fun cancelAll(context: Context) {
                val work = WorkManager.getInstance(context)
                work.cancelAllWorkByTag(TAG)
                work.pruneWork()
            }
        }
    }
