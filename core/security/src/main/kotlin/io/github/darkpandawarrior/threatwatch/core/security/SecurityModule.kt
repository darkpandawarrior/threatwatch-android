package io.github.darkpandawarrior.threatwatch.core.security

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SecurityModule {
    @Provides
    @Singleton
    fun secretBox(): SecretBox = AndroidKeystoreKey.secretBox()

    @Provides
    @Singleton
    fun defaultSecurityPolicy(): DefaultSecurityPolicy = DefaultSecurityPolicy()

    @Provides
    fun securityPolicy(policy: DefaultSecurityPolicy): SecurityPolicy = policy

    @Provides
    fun securityPolicyControls(policy: DefaultSecurityPolicy): SecurityPolicyControls = policy
}
