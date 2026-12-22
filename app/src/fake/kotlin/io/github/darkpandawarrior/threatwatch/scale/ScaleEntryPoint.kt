package io.github.darkpandawarrior.threatwatch.scale

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.darkpandawarrior.threatwatch.core.network.RequestLog
import io.github.darkpandawarrior.threatwatch.core.domain.InsightRepository
import io.github.darkpandawarrior.threatwatch.core.network.BackendControls
import io.github.darkpandawarrior.threatwatch.feature.debug.StressRun

/** What the tests reach in the running fake app: its server's controls, the server's list, the stress run and the requests made. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface ScaleEntryPoint {
    fun backend(): BackendControls

    fun insights(): InsightRepository

    fun stress(): StressRun

    fun requestLog(): RequestLog
}
