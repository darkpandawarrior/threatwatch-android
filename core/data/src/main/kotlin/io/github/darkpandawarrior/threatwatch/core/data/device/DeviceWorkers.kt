package io.github.darkpandawarrior.threatwatch.core.data.device

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.Data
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
import java.util.concurrent.TimeUnit
import javax.inject.Inject

internal const val REGISTER_WORK = "register-device"
internal const val REVOKE_WORK = "revoke-device"
internal const val KEY_DEVICE_ID = "device_id"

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
        override suspend fun doWork(): Result = runner.register().toWorkResult(runAttemptCount)
    }

@HiltWorker
class RevokeDeviceWorker
    @AssistedInject
    constructor(
        @Assisted appContext: Context,
        @Assisted params: WorkerParameters,
        private val runner: DeviceRegistrationRunner,
    ) : CoroutineWorker(appContext, params) {
        override suspend fun doWork(): Result {
            val id = inputData.getString(KEY_DEVICE_ID) ?: return Result.failure()
            return runner.revoke(id).toWorkResult(runAttemptCount)
        }
    }

class WorkManagerDeviceWorkScheduler
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : DeviceWorkScheduler {
        private fun request(
            worker: Class<out ListenableWorker>,
            input: Data = Data.EMPTY,
        ): OneTimeWorkRequest =
            OneTimeWorkRequest.Builder(worker)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .setInputData(input)
                .build()

        override fun enqueueRegister() {
            WorkManager.getInstance(context)
                .enqueueUniqueWork(REGISTER_WORK, ExistingWorkPolicy.REPLACE, request(RegisterDeviceWorker::class.java))
        }

        override fun enqueueRevoke(deviceId: String) {
            val input = Data.Builder().putString(KEY_DEVICE_ID, deviceId).build()
            // APPEND_OR_REPLACE: revokes for different devices queue instead of cancelling each other.
            WorkManager.getInstance(context)
                .enqueueUniqueWork(REVOKE_WORK, ExistingWorkPolicy.APPEND_OR_REPLACE, request(RevokeDeviceWorker::class.java, input))
        }
    }
