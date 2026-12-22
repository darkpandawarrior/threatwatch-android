package io.github.darkpandawarrior.threatwatch.core.testing

import io.github.darkpandawarrior.threatwatch.core.domain.LiveCheck
import io.github.darkpandawarrior.threatwatch.core.domain.LiveState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** A [LiveCheck] a test drives by hand: set [state] as if a check had just run. */
class FakeLiveCheck : LiveCheck {
    override val state = MutableStateFlow(LiveState())
    var shown = 0

    override suspend fun showNew() {
        shown++
        state.update { it.copy(newKeys = emptySet()) }
    }

    /** A check that found [keys]. */
    fun found(vararg keys: String) = state.update { it.copy(newKeys = it.newKeys + keys, revision = it.revision + 1) }
}
