package io.github.darkpandawarrior.threatwatch.core.data.device

import io.github.darkpandawarrior.threatwatch.core.network.auth.AccessToken
import io.github.darkpandawarrior.threatwatch.core.network.auth.SessionFlagStore
import io.github.darkpandawarrior.threatwatch.core.network.auth.TokenSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.util.concurrent.CopyOnWriteArrayList

class InMemoryPushTokenStore(initial: PushTokenState = PushTokenState()) : PushTokenStore {
    private val flow = MutableStateFlow(initial)
    override val state: Flow<PushTokenState> = flow.map { it }

    val current: PushTokenState get() = flow.value

    override suspend fun setLatestToken(token: String) {
        flow.value = flow.value.copy(latestToken = token)
    }

    override suspend fun markRegistered(
        token: String,
        deviceId: String,
    ) {
        flow.value = flow.value.copy(registeredToken = token, deviceId = deviceId)
    }

    override suspend fun clearRegistration() {
        flow.value = flow.value.copy(registeredToken = null, deviceId = null)
    }
}

class RecordingScheduler : DeviceWorkScheduler {
    val calls = CopyOnWriteArrayList<String>()

    override fun enqueueRegister() {
        calls += "register"
    }

    override fun enqueueRevoke(deviceId: String) {
        calls += "revoke:$deviceId"
    }
}

class FlagStore(signedOut: Boolean = false) : SessionFlagStore {
    private val flag = MutableStateFlow(signedOut)
    override val signedOut: Flow<Boolean> = flag

    override suspend fun setSignedOut(value: Boolean) {
        flag.value = value
    }
}

class FixedTokenSource : TokenSource {
    override suspend fun refresh() = AccessToken("fresh")
}
