package io.github.darkpandawarrior.threatwatch.feature.subscriptions

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.time.Clock
import java.time.Instant
import javax.inject.Inject

/**
 * "What time is it, once a minute". Behind an interface so a test drives the countdown by hand instead of
 * waiting. Collect it with the lifecycle (`collectAsStateWithLifecycle`), so a screen in the background does not
 * wake the CPU every minute.
 */
interface MinuteTicker {
    /** Emits now straight away, then again at every minute boundary. */
    fun ticks(): Flow<Instant>
}

class SystemMinuteTicker
    @Inject
    constructor() : MinuteTicker {
        private val clock: Clock = Clock.systemUTC()

        override fun ticks(): Flow<Instant> =
            flow {
                while (true) {
                    val now = Instant.now(clock)
                    emit(now)
                    // Aligned to the boundary, so the text flips when the minute does, not up to 59 s late.
                    delay(MILLIS_PER_MINUTE - now.toEpochMilli() % MILLIS_PER_MINUTE)
                }
            }

        private companion object {
            const val MILLIS_PER_MINUTE = 60_000L
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class SubscriptionsModule {
    @Binds abstract fun minuteTicker(impl: SystemMinuteTicker): MinuteTicker
}
