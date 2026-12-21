package io.github.darkpandawarrior.threatwatch.core.network.auth

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.atomic.AtomicInteger

class InMemoryFlagStore(signedOut: Boolean = false) : SessionFlagStore {
    private val flag = MutableStateFlow(signedOut)
    override val signedOut: Flow<Boolean> = flag

    override suspend fun setSignedOut(value: Boolean) {
        flag.value = value
    }
}

/** Counts refreshes; [delayMs] makes each one slow; [fail] makes it throw; [issue] picks the token value. */
class CountingTokenSource(
    private val delayMs: Long = 0,
    private val fail: Boolean = false,
    private val issue: (Int) -> String = { "fresh" },
) : TokenSource {
    val calls = AtomicInteger()

    override suspend fun refresh(): AccessToken {
        val n = calls.incrementAndGet()
        if (delayMs > 0) delay(delayMs)
        if (fail) error("refresh failed")
        return AccessToken(issue(n))
    }
}
