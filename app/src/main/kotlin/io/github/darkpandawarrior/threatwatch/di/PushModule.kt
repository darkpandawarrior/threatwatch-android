package io.github.darkpandawarrior.threatwatch.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.darkpandawarrior.threatwatch.core.data.push.AlertPicture
import io.github.darkpandawarrior.threatwatch.core.data.push.FcmTokenFetcher
import io.github.darkpandawarrior.threatwatch.push.AlertDialPicture
import io.github.darkpandawarrior.threatwatch.push.FirebaseTokenFetcher

@Module
@InstallIn(SingletonComponent::class)
abstract class PushModule {
    @Binds abstract fun fcmTokenFetcher(impl: FirebaseTokenFetcher): FcmTokenFetcher

    @Binds abstract fun alertPicture(impl: AlertDialPicture): AlertPicture
}
