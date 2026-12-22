package io.github.darkpandawarrior.threatwatch.feature.debug

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.random.Random

/** Where the stress run is. */
sealed interface StressState {
    data object Idle : StressState

    data class Running(val seed: Long, val step: Int, val steps: Int) : StressState

    data class Done(val report: StressReport) : StressState
}

@HiltViewModel
class StressViewModel
    @Inject
    constructor(
        private val stress: StressRun,
    ) : ViewModel() {
        private val _state = MutableStateFlow<StressState>(StressState.Idle)
        val state: StateFlow<StressState> = _state.asStateFlow()

        /** Starts a run with [seed], or with a new one when it is null. One run at a time. */
        fun run(seed: Long?) {
            if (_state.value is StressState.Running) return
            val used = seed ?: Random.nextLong(1, 1_000_000)
            _state.value = StressState.Running(used, 0, StressRun.STEPS)
            viewModelScope.launch {
                _state.value = StressState.Done(stress.run(used) { _state.value = StressState.Running(used, it, StressRun.STEPS) })
            }
        }
    }
