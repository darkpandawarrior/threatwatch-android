package io.github.darkpandawarrior.threatwatch.scale

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.darkpandawarrior.threatwatch.core.domain.InsightRepository
import io.github.darkpandawarrior.threatwatch.core.network.BackendControls
import io.github.darkpandawarrior.threatwatch.feature.debug.StressRun

/** What the scale proofs reach in the running fake app: its server's controls, the server's list and the stress run. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface ScaleEntryPoint {
    fun backend(): BackendControls

    fun insights(): InsightRepository

    fun stress(): StressRun
}
