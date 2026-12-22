package io.github.darkpandawarrior.threatwatch.core.data.device

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.Constraints
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.darkpandawarrior.threatwatch.core.database.BackendId
import java.util.concurrent.TimeUnit
import javax.inject.Inject

internal const val REGISTER_WORK = "register-device"

/** WorkManager keeps retrying with growing delays; stop after this many so a dead endpoint does not retry for days. */
internal const val MAX_ATTEMPTS = 8

internal fun DeviceRun.toWorkResult(attempt: Int): ListenableWorker.Result =
    when (this) {
        DeviceRun.Done, DeviceRun.SkippedSignedOut -> ListenableWorker.Result.success()
        DeviceRun.Retry -> if (attempt + 1 >= MAX_ATTEMPTS) ListenableWorker.Result.failure() else ListenableWorker.Result.retry()
        DeviceRun.GaveUp -> ListenableWorker.Result.failure()
    }

@HiltWorker
class RegisterDeviceWorker
    @AssistedInject
    constructor(
        @Assisted appContext: Context,
        @Assisted params: WorkerParameters,
        private val runner: DeviceRegistrationRunner,
    ) : CoroutineWorker(appContext, params) {
        override suspend fun doWork(): Result = runner.register(runAttemptCount).toWorkResult(runAttemptCount)
    }

class WorkManagerDeviceWorkScheduler
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val backend: BackendId,
    ) : DeviceWorkScheduler {
        private fun request(worker: Class<out ListenableWorker>): OneTimeWorkRequest =
            OneTimeWorkRequest.Builder(worker)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()

        override fun enqueueRegister(replace: Boolean) {
            val policy = if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
            // Named per backend: a run left waiting by a build for another one must not hold this one's back.
            WorkManager.getInstance(context)
                .enqueueUniqueWork("$REGISTER_WORK ${backend.value}", policy, request(RegisterDeviceWorker::class.java))
        }
    }
