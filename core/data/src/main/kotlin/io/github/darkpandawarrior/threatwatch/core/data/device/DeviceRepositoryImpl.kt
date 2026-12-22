package io.github.darkpandawarrior.threatwatch.core.data.device

import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionErrorSink
import io.github.darkpandawarrior.threatwatch.core.data.subscription.WireFormatException
import io.github.darkpandawarrior.threatwatch.core.data.subscription.call
import io.github.darkpandawarrior.threatwatch.core.data.subscription.outcomeOf
import io.github.darkpandawarrior.threatwatch.core.data.subscription.parseInstant
import io.github.darkpandawarrior.threatwatch.core.domain.DeviceRepository
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.DevicePlatform
import io.github.darkpandawarrior.threatwatch.core.model.NotificationDevice
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.dto.NotificationDeviceDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.RegisterDeviceRequest
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkError
import io.github.darkpandawarrior.threatwatch.core.network.error.NetworkResult
import io.github.darkpandawarrior.threatwatch.core.network.error.apiCall
import javax.inject.Inject
import javax.inject.Singleton

internal const val REGISTER_ENDPOINT = "devices.register"

/** The label shown next to this phone in the server's device list. */
fun interface DeviceLabelProvider {
    fun label(): String
}

class BuildDeviceLabelProvider @Inject constructor() : DeviceLabelProvider {
    override fun label(): String = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim()
}

internal fun NotificationDeviceDto.toModel(): NotificationDevice =
    NotificationDevice(
        id = id,
        platform = DevicePlatform.entries.firstOrNull { it.wireName == platform } ?: throw WireFormatException("unknown platform: $platform"),
        label = deviceLabel,
        revokedAt = revokedAt?.let(::parseInstant),
    )

@Singleton
class DeviceRepositoryImpl
    @Inject
    constructor(
        private val api: ThreatWatchApi,
        private val store: PushTokenStore,
        private val labels: DeviceLabelProvider,
        private val errors: SubscriptionErrorSink,
    ) : DeviceRepository {
        override suspend fun register(token: String): Outcome<NotificationDevice> = register(token) {}

        /** [register], handing over a failure as the network saw it too: the typed one has lost the status code. */
        internal suspend fun register(
            token: String,
            onFailure: (NetworkError) -> Unit,
        ): Outcome<NotificationDevice> {
            val result =
                apiCall { api.registerDevice(RegisterDeviceRequest(DevicePlatform.Android.wireName, token, labels.label())).toModel() }
            if (result is NetworkResult.Failure) onFailure(result.error)
            return errors.outcomeOf(REGISTER_ENDPOINT, result)
        }

        /** Revokes the device this phone registered; a no-op success when it has none. */
        override suspend fun revoke(endedSessionToken: String?): Outcome<Unit> {
            val id = store.snapshot().deviceId ?: return Outcome.Success(Unit)
            val result = errors.call("devices.revoke") { api.revokeDevice(id, endedSessionToken?.let { "Bearer $it" }) }
            // 404 counts as success: the device is already gone, which is what was asked.
            if (result is Outcome.Failure && result.error != DataError.NotFound) return result
            store.clearRegistration()
            return Outcome.Success(Unit)
        }
    }
