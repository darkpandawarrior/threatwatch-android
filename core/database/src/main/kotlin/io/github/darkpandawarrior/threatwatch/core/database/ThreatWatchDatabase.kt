package io.github.darkpandawarrior.threatwatch.core.database

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * The offline cache. The server is the source of truth, but the schema is still exported and versioned.
 * No destructive fallback is configured: a schema change needs an explicit `Migration`, so that an update
 * does not wipe the offline feed.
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
        /** The file before there was one per backend. */
        const val NAME = "threatwatch.db"
    }
}
