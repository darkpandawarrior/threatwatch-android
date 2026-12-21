package io.github.darkpandawarrior.threatwatch.core.database

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * The offline cache. Nothing here is the source of truth (the server is), but the schema is still
 * exported and versioned: a future change ships an explicit `Migration`, never a destructive fallback,
 * so an app update can never silently wipe a user's offline feed or crash on open.
 */
@Database(
    entities = [StoryCardEntity::class, StoryDetailEntity::class, RemoteKeysEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class ThreatWatchDatabase : RoomDatabase() {
    abstract fun feedDao(): FeedDao

    abstract fun storyDetailDao(): StoryDetailDao

    companion object {
        const val NAME = "threatwatch.db"
    }
}
