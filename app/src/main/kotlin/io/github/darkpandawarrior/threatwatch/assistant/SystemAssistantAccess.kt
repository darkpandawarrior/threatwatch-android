package io.github.darkpandawarrior.threatwatch.assistant

import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionManager
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.darkpandawarrior.threatwatch.core.data.settings.AppSettings
import io.github.darkpandawarrior.threatwatch.core.domain.AssistantAccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps the system's enabled state of each function in step with the stored switch. */
@Singleton
class SystemAssistantAccess
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val settings: AppSettings,
    ) : AssistantAccess {
        override val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA

        override val enabled: Flow<Boolean> = settings.prefs.map { it.assistantAccess }.distinctUntilChanged()

        override suspend fun setEnabled(on: Boolean) {
            settings.setAssistantAccess(on)
            sync()
        }

        suspend fun sync() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) apply(enabled.first())
        }

        /** A function the system would not switch is still refused by `AssistantFunctions` while the switch is off. */
        @RequiresApi(Build.VERSION_CODES.BAKLAVA)
        private suspend fun apply(on: Boolean) {
            val manager = AppFunctionManager.getInstance(context) ?: return
            val state = if (on) AppFunctionManager.APP_FUNCTION_STATE_ENABLED else AppFunctionManager.APP_FUNCTION_STATE_DISABLED
            with(ThreatWatchAppFunctionService) {
                listOf(FUNCTION_ID_NEXT_ALERT, FUNCTION_ID_LATEST_TITLES, FUNCTION_ID_PAUSE_WATCH, FUNCTION_ID_RESUME_WATCH)
            }.forEach { id ->
                try {
                    manager.setAppFunctionEnabled(id, state)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Not indexed yet, or no AppFunctions on this build of Android. The next start tries again.
                }
            }
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class AssistantModule {
    @Binds
    abstract fun assistantAccess(impl: SystemAssistantAccess): AssistantAccess
}
