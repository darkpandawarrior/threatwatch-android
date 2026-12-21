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

/** A real Room database held in memory (Robolectric supplies the SQLite), the same schema the app ships. */
fun inMemoryDatabase(): ThreatWatchDatabase =
    Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), ThreatWatchDatabase::class.java).allowMainThreadQueries().build()
