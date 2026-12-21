package io.github.darkpandawarrior.threatwatch.core.network.di

import dagger.BindsOptionalOf
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.darkpandawarrior.threatwatch.core.network.CertificatePins

/**
 * Declares certificate pins as an optional binding: the live flavor provides them (from the build),
 * the fake flavor does not and the client simply runs without a pinner.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class TransportModule {
    @BindsOptionalOf
    abstract fun certificatePins(): CertificatePins
}
