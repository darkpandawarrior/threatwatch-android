package io.github.darkpandawarrior.threatwatch.core.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.darkpandawarrior.threatwatch.core.data.device.BuildDeviceLabelProvider
import io.github.darkpandawarrior.threatwatch.core.data.device.DataStorePushTokenStore
import io.github.darkpandawarrior.threatwatch.core.data.device.DeviceLabelProvider
import io.github.darkpandawarrior.threatwatch.core.data.device.DeviceRepositoryImpl
import io.github.darkpandawarrior.threatwatch.core.data.device.DeviceWorkScheduler
import io.github.darkpandawarrior.threatwatch.core.data.device.PushTokenStore
import io.github.darkpandawarrior.threatwatch.core.data.device.WorkManagerDeviceWorkScheduler
import io.github.darkpandawarrior.threatwatch.core.data.emptyIfDamaged
import io.github.darkpandawarrior.threatwatch.core.data.subscription.PauseSender
import io.github.darkpandawarrior.threatwatch.core.data.subscription.ReporterSubscriptionErrorSink
import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionControlsImpl
import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionErrorSink
import io.github.darkpandawarrior.threatwatch.core.data.subscription.SubscriptionRepositoryImpl
import io.github.darkpandawarrior.threatwatch.core.database.BackendId
import io.github.darkpandawarrior.threatwatch.core.domain.DeviceRepository
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionControls
import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.security.SecretBox
import javax.inject.Singleton

/** Creates `push_token.preferences_pb`. Private: the store is the only reader. */
private val Context.pushTokenDataStore: DataStore<Preferences> by preferencesDataStore(name = "push_token", corruptionHandler = emptyIfDamaged)

/**
 * Bindings for the subscription and device data, separate from the news `DataModule`.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class SubscriptionDataModule {
    @Binds abstract fun subscriptionRepository(impl: SubscriptionRepositoryImpl): SubscriptionRepository

    @Binds abstract fun subscriptionControls(impl: SubscriptionControlsImpl): SubscriptionControls

    @Binds abstract fun pauseSender(impl: SubscriptionRepositoryImpl): PauseSender

    @Binds abstract fun deviceRepository(impl: DeviceRepositoryImpl): DeviceRepository

    @Binds abstract fun deviceWorkScheduler(impl: WorkManagerDeviceWorkScheduler): DeviceWorkScheduler

    @Binds abstract fun deviceLabelProvider(impl: BuildDeviceLabelProvider): DeviceLabelProvider

    @Binds abstract fun errorSink(impl: ReporterSubscriptionErrorSink): SubscriptionErrorSink

    companion object {
        @Provides
        @Singleton
        fun pushTokenStore(
            @ApplicationContext context: Context,
            secretBox: SecretBox,
            backend: BackendId,
        ): PushTokenStore = DataStorePushTokenStore(context.pushTokenDataStore, secretBox, backend.value)
    }
}
