package io.github.darkpandawarrior.threatwatch.assistant

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionAppUnknownException
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionDeniedException
import androidx.appfunctions.AppFunctionElementNotFoundException
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.github.darkpandawarrior.threatwatch.core.data.assistant.AssistantFunctions
import io.github.darkpandawarrior.threatwatch.core.data.assistant.AssistantRefused

/**
 * The functions offered to the phone's assistant. The compiler generates `ThreatWatchAppFunctionService` from this
 * class. All are off until [SystemAssistantAccess] turns them on, and each is checked again in [AssistantFunctions].
 */
@RequiresApi(Build.VERSION_CODES.BAKLAVA)
@AppFunctionServiceEntryPoint(serviceName = "ThreatWatchAppFunctionService", appFunctionXmlFileName = "threatwatch_functions")
abstract class AppFunctionsBase : AppFunctionService() {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun assistantFunctions(): AssistantFunctions
    }

    private val functions by lazy {
        EntryPointAccessors.fromApplication(applicationContext, Dependencies::class.java).assistantFunctions()
    }

    /**
     * When the next alert of a ThreatWatch watch is due.
     *
     * @param watchName The exact name of the watch.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true, isEnabled = false)
    suspend fun nextAlert(watchName: String): String = answer { functions.nextAlert(watchName) }

    /**
     * Titles of the latest stories a ThreatWatch watch matches. Only stories marked TLP CLEAR or GREEN.
     *
     * @param watchName The exact name of the watch.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true, isEnabled = false)
    suspend fun latestTitles(watchName: String): List<String> = answer { functions.latestTitles(watchName) }

    /**
     * Pauses the alerts of a ThreatWatch watch.
     *
     * @param watchName The exact name of the watch.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true, isEnabled = false)
    suspend fun pauseWatch(watchName: String): String = answer { functions.setPaused(watchName, paused = true) }

    /**
     * Resumes the alerts of a paused ThreatWatch watch.
     *
     * @param watchName The exact name of the watch.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true, isEnabled = false)
    suspend fun resumeWatch(watchName: String): String = answer { functions.setPaused(watchName, paused = false) }

    private suspend fun <T> answer(call: suspend () -> T): T =
        try {
            call()
        } catch (e: AssistantRefused) {
            throw when (e.reason) {
                AssistantRefused.Reason.NoSuchWatch -> AppFunctionElementNotFoundException(e.reason.message)
                AssistantRefused.Reason.Unavailable -> AppFunctionAppUnknownException(e.reason.message)
                else -> AppFunctionDeniedException(e.reason.message)
            }
        }
}
