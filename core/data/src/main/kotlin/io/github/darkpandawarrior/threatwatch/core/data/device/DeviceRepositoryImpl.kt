package io.github.darkpandawarrior.threatwatch.core.data.device

import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionErrorSink
import io.github.darkpandawarrior.threatwatch.core.data.subscription.WireFormatException
import io.github.darkpandawarrior.threatwatch.core.data.subscription.call
import io.github.darkpandawarrior.threatwatch.core.data.subscription.parseInstant
import io.github.darkpandawarrior.threatwatch.core.domain.DeviceRepository
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.DevicePlatform
import io.github.darkpandawarrior.threatwatch.core.model.NotificationDevice
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.network.ThreatWatchApi
import io.github.darkpandawarrior.threatwatch.core.network.dto.NotificationDeviceDto
import io.github.darkpandawarrior.threatwatch.core.network.dto.RegisterDeviceRequest
import javax.inject.Inject
import javax.inject.Singleton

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
        override suspend fun register(token: String): Outcome<NotificationDevice> =
            errors.call("devices.register") {
                api.registerDevice(RegisterDeviceRequest(DevicePlatform.Android.wireName, token, labels.label())).toModel()
            }

        /** Revokes the device this phone registered; a no-op success when it has none. */
        override suspend fun revoke(): Outcome<Unit> {
            val id = store.snapshot().deviceId ?: return Outcome.Success(Unit)
            return revokeById(id).also { if (it is Outcome.Success) store.clearRegistration() }
        }

        /** 404 counts as success: the device is already gone, which is what was asked. */
        suspend fun revokeById(deviceId: String): Outcome<Unit> =
            when (val result = errors.call("devices.revoke") { api.revokeDevice(deviceId) }) {
                is Outcome.Success -> Outcome.Success(Unit)
                is Outcome.Failure -> if (result.error == DataError.NotFound) Outcome.Success(Unit) else result
            }
    }
