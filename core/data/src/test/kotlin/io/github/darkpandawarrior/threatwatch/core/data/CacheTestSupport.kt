package io.github.darkpandawarrior.threatwatch.core.data

import androidx.room.Room
import io.github.darkpandawarrior.threatwatch.core.database.ThreatWatchDatabase
import org.robolectric.RuntimeEnvironment

/** Records what the data layer reports, so a test can assert "this failure was (not) worth a non-fatal". */
class RecordingErrorReporter : ErrorReporter {
    val recorded = mutableListOf<Pair<Throwable, Map<String, String>>>()

    override fun recordNonFatal(
        throwable: Throwable,
        keys: Map<String, String>,
    ) {
        recorded += throwable to keys
    }
}

/** Stands where Crashlytics does and keeps all it is handed. */
class RecordingCrashSink : CrashSink {
    val keys = mutableMapOf<String, String>()
    val recorded = mutableListOf<Throwable>()
    private val lines = mutableListOf<String>()

    override fun setCustomKey(key: String, value: String) {
        keys[key] = value
    }

    override fun setUserId(id: String) {
        lines += id
    }

    override fun log(message: String) {
        lines += message
    }

    override fun recordException(throwable: Throwable) {
        recorded += throwable
    }

    /** Keys, breadcrumbs and each exception with its causes and suppressed exceptions, as one string. */
    fun everything(): String = (keys.values + lines + recorded.map { it.stackTraceToString() }).joinToString("\n")
}

/** A real Room database held in memory (Robolectric supplies the SQLite), the same schema the app ships. */
fun inMemoryDatabase(): ThreatWatchDatabase =
    Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), ThreatWatchDatabase::class.java).allowMainThreadQueries().build()
