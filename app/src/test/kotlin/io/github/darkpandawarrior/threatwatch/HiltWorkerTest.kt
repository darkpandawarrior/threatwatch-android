package io.github.darkpandawarrior.threatwatch

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import io.github.darkpandawarrior.threatwatch.widget.WidgetRefreshWorker
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every `@HiltWorker` in the project is made through the app's own [androidx.hilt.work.HiltWorkerFactory]. A module
 * that has the annotation but not the androidx.hilt compiler builds cleanly and fails only when the work runs.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HiltWorkerTest {
    private val app = RuntimeEnvironment.getApplication() as ThreatWatchApp

    @Test
    fun `the Hilt worker factory makes every HiltWorker of every module`() {
        val workers = hiltWorkers()
        assertTrue(WidgetRefreshWorker::class.java.name in workers, "The search found only $workers")

        assertEquals(emptyList(), workers.filterNot(::madeByHilt))
    }

    private fun madeByHilt(className: String): Boolean {
        var made: ListenableWorker? = null
        val hiltOnly =
            object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters,
                ): ListenableWorker? = app.workerFactory.createWorker(appContext, workerClassName, workerParameters).also { made = it }
            }
        // With nothing from Hilt, WorkManager tries a two-argument constructor, which these classes do not have.
        runCatching {
            TestListenableWorkerBuilder
                .from(app, Class.forName(className).asSubclass(ListenableWorker::class.java))
                .setWorkerFactory(hiltOnly)
                .build()
        }.onFailure { println("$className: $it") }
        return made != null
    }

    /** Unit tests run in the module's directory, so the project is one up. */
    private fun hiltWorkers(): List<String> =
        File("..")
            .canonicalFile
            .walkTopDown()
            .onEnter { it.name != "build" && !it.name.startsWith(".") }
            .filter { it.extension == "kt" && "/src/main/" in it.invariantSeparatorsPath }
            .flatMap { file ->
                val source = file.readText()
                val pkg = Regex("""(?m)^package ([\w.]+)""").find(source)?.groupValues?.get(1)
                // At the start of a line, so a mention in a comment does not count.
                Regex("""(?m)^[ \t]*@HiltWorker\b[\s\S]*?\bclass (\w+)""").findAll(source).map { "$pkg.${it.groupValues[1]}" }
            }.toList()
}
